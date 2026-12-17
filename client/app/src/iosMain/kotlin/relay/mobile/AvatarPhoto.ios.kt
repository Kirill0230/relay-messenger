@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)

package relay.mobile

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import org.jetbrains.skia.Image
import platform.CoreGraphics.CGImageCreateWithImageInRect
import platform.CoreGraphics.CGImageRelease
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.Foundation.NSData
import platform.Foundation.create
import platform.UIKit.*
import platform.darwin.NSObject
import platform.posix.memcpy

@Composable
internal actual fun rememberAvatarPicker(onPicked: (ByteArray?) -> Unit): () -> Unit {
    val callback = rememberUpdatedState(onPicked)
    val delegate = remember {
        object : NSObject(), UIImagePickerControllerDelegateProtocol, UINavigationControllerDelegateProtocol {
            override fun imagePickerController(
                picker: UIImagePickerController,
                didFinishPickingMediaWithInfo: Map<Any?, *>,
            ) {
                val photo = (didFinishPickingMediaWithInfo[UIImagePickerControllerOriginalImage] as? UIImage)
                    ?.avatarJpeg()
                picker.dismissViewControllerAnimated(true) { callback.value(photo) }
            }

            override fun imagePickerControllerDidCancel(picker: UIImagePickerController) {
                picker.dismissViewControllerAnimated(true, completion = null)
            }
        }
    }
    return pick@{
        var presenter = UIApplication.sharedApplication.keyWindow?.rootViewController ?: return@pick
        while (presenter.presentedViewController != null) presenter = presenter.presentedViewController!!
        val picker = UIImagePickerController()
        picker.sourceType = UIImagePickerControllerSourceType.UIImagePickerControllerSourceTypePhotoLibrary
        picker.delegate = delegate
        presenter.presentViewController(picker, animated = true, completion = null)
    }
}

private fun UIImage.avatarJpeg(): ByteArray? {
    val width = size.useContents { width }
    val height = size.useContents { height }
    if (width <= 0 || height <= 0) return null
    val scale = minOf(1.0, 512.0 / maxOf(width, height))
    UIGraphicsBeginImageContextWithOptions(CGSizeMake(width * scale, height * scale), true, 1.0)
    val image = try {
        drawInRect(CGRectMake(0.0, 0.0, width * scale, height * scale))
        UIGraphicsGetImageFromCurrentImageContext()
    } finally {
        UIGraphicsEndImageContext()
    } ?: return null
    return UIImageJPEGRepresentation(image, 0.85)?.toByteArray()
}

private fun NSData.toByteArray() = ByteArray(length.toInt()).also { result ->
    if (result.isNotEmpty()) result.usePinned { memcpy(it.addressOf(0), bytes, length) }
}

internal actual fun decodeAvatar(bytes: ByteArray): ImageBitmap? =
    runCatching { Image.makeFromEncoded(bytes).toComposeImageBitmap() }.getOrNull()

internal fun nativeAvatarImage(bytes: ByteArray): UIImage? = if (bytes.isEmpty()) null else
    bytes.usePinned { pinned ->
        UIImage(data = NSData.create(bytes = pinned.addressOf(0), length = bytes.size.convert()))
    }

internal actual fun cropAvatar(bytes: ByteArray, left: Int, top: Int, side: Int): ByteArray? =
    bytes.usePinned { pinned ->
        val data = NSData.create(bytes = pinned.addressOf(0), length = bytes.size.convert())
        val image = UIImage(data = data)
        val source = image.CGImage ?: return@usePinned null
        val region = CGRectMake(left.toDouble(), top.toDouble(), side.toDouble(), side.toDouble())
        val cropped = CGImageCreateWithImageInRect(source, region) ?: return@usePinned null
        try {
            UIImageJPEGRepresentation(UIImage.imageWithCGImage(cropped), 0.9)?.toByteArray()
        } finally {
            CGImageRelease(cropped)
        }
    }
