@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)

package relay.mobile

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.window.ComposeUIViewController
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.produceState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.UIKitView
import kotlinx.cinterop.ObjCAction
import kotlinx.cinterop.useContents
import kotlinx.coroutines.CancellationException
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.Foundation.NSSelectorFromString
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSAttributedString
import platform.Foundation.create
import platform.UIKit.*
import platform.darwin.NSObject

internal actual val usesIosChrome = true

private class ButtonAction(val open: () -> Unit) : NSObject() {
    @ObjCAction
    fun invokeAction() = open()
}

@Composable
internal actual fun PlatformHeader(
    account: String?,
    accountId: String?,
    onBack: (() -> Unit)?,
    onProfile: (() -> Unit)?,
    onNewChat: (() -> Unit)?,
) {
    val back = rememberUpdatedState(onBack)
    val backAction = remember { ButtonAction { back.value?.invoke() } }
    val callback = rememberUpdatedState(onProfile)
    val action = remember { ButtonAction { callback.value?.invoke() } }
    val newChat = rememberUpdatedState(onNewChat)
    val composeAction = remember { ButtonAction { newChat.value?.invoke() } }
    UIKitView(
        modifier = Modifier.fillMaxWidth().height(46.dp),
        factory = {
            UINavigationBar().apply {
                val style = UINavigationBarAppearance().apply {
                    configureWithOpaqueBackground()
                    backgroundColor = UIColor.systemGroupedBackgroundColor
                    shadowColor = UIColor.clearColor
                }
                standardAppearance = style
                scrollEdgeAppearance = style
                pushNavigationItem(UINavigationItem(title = "Relay"), animated = false)
            }
        },
        update = { bar ->
            val profile = account?.let {
                UIBarButtonItem(
                    title = if (onNewChat != null && it.length > 16) it.take(15) + "…" else it,
                    style = UIBarButtonItemStyle.UIBarButtonItemStylePlain,
                    target = action,
                    action = NSSelectorFromString("invokeAction"),
                ).apply { setEnabled(onProfile != null) }
            }
            val compose = onNewChat?.let {
                UIBarButtonItem(
                    image = UIImage.systemImageNamed("square.and.pencil"),
                    style = UIBarButtonItemStyle.UIBarButtonItemStylePlain,
                    target = composeAction,
                    action = NSSelectorFromString("invokeAction"),
                ).apply { accessibilityLabel = "Создать группу" }
            }
            bar.topItem?.leftBarButtonItem = onBack?.let {
                UIBarButtonItem(
                    image = UIImage.systemImageNamed("chevron.backward"),
                    style = UIBarButtonItemStyle.UIBarButtonItemStylePlain,
                    target = backAction,
                    action = NSSelectorFromString("invokeAction"),
                ).apply { accessibilityLabel = "Назад к чатам" }
            }
            bar.topItem?.rightBarButtonItems = listOfNotNull(compose, profile)
        },
    )
}

private class RelayGlassBar(actions: List<ButtonAction>) : UIVisualEffectView(
    effect = if (NSProcessInfo.processInfo.operatingSystemVersion.useContents { majorVersion >= 26 }) {
        UIGlassEffect.effectWithStyle(UIGlassEffectStyle.UIGlassEffectStyleRegular)
    } else {
        UIBlurEffect.effectWithStyle(UIBlurEffectStyle.UIBlurEffectStyleSystemMaterial)
    },
) {
    val buttons = actions.map { action ->
        UIButton.buttonWithType(UIButtonTypeSystem).apply {
            addTarget(action, NSSelectorFromString("invokeAction"), UIControlEventTouchUpInside)
        }
    }

    init {
        if (NSProcessInfo.processInfo.operatingSystemVersion.useContents { majorVersion >= 26 }) {
            cornerConfiguration = UICornerConfiguration.capsuleConfiguration()
        } else {
            layer.cornerRadius = 29.0
            clipsToBounds = true
        }
        val stack = UIStackView(arrangedSubviews = buttons).apply {
            distribution = UIStackViewDistributionFillEqually
            spacing = 2.0
            translatesAutoresizingMaskIntoConstraints = false
        }
        contentView.addSubview(stack)
        NSLayoutConstraint.activateConstraints(
            listOf(
                stack.leadingAnchor.constraintEqualToAnchor(contentView.leadingAnchor, constant = 5.0),
                stack.trailingAnchor.constraintEqualToAnchor(contentView.trailingAnchor, constant = -5.0),
                stack.topAnchor.constraintEqualToAnchor(contentView.topAnchor, constant = 4.0),
                stack.bottomAnchor.constraintEqualToAnchor(contentView.bottomAnchor, constant = -4.0),
            ),
        )
    }
}

@Composable
internal actual fun PlatformNavigation(current: Menu, enabled: Boolean, accountId: String, select: (Menu) -> Unit) {
    val callback = rememberUpdatedState(select)
    val actions = remember { Menu.entries.map { menu -> ButtonAction { callback.value(menu) } } }
    val bar = remember { RelayGlassBar(actions) }
    val api = LocalAvatarApi.current
    val profileIcon by produceState<UIImage?>(null, accountId, api?.avatarRevision) {
        try {
            value = api?.avatar(accountId)?.let(::tabAvatar)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // The gear remains visible if the account photo cannot be fetched.
        }
    }
    DisposableEffect(bar) {
        val root = UIApplication.sharedApplication.keyWindow?.rootViewController?.view
        if (root != null) {
            bar.translatesAutoresizingMaskIntoConstraints = false
            root.addSubview(bar)
            val bounds = root.safeAreaLayoutGuide
            NSLayoutConstraint.activateConstraints(
                listOf(
                    bar.leadingAnchor.constraintEqualToAnchor(bounds.leadingAnchor, constant = 16.0),
                    bar.trailingAnchor.constraintEqualToAnchor(bounds.trailingAnchor, constant = -16.0),
                    bar.bottomAnchor.constraintEqualToAnchor(bounds.bottomAnchor, constant = -4.0),
                    bar.heightAnchor.constraintEqualToConstant(58.0),
                ),
            )
        }
        onDispose { bar.removeFromSuperview() }
    }
    SideEffect {
        bar.buttons.zip(Menu.entries).forEach { (button, menu) ->
            val symbol = when (menu) {
                Menu.Chats -> "bubble.left.and.bubble.right"
                Menu.Search -> "magnifyingglass"
                Menu.Group -> "person.2"
                Menu.Settings -> "gearshape"
            }
            button.configuration = UIButtonConfiguration.plainButtonConfiguration().apply {
                attributedTitle = NSAttributedString.create(
                    string = menu.label,
                    attributes = mapOf(NSFontAttributeName to UIFont.systemFontOfSize(11.0)),
                )
                image = if (menu == Menu.Settings && profileIcon != null) profileIcon
                else UIImage.systemImageNamed(symbol, UIImageSymbolConfiguration.configurationWithPointSize(20.0))
                imagePlacement = NSDirectionalRectEdgeTop
                imagePadding = 3.0
                contentInsets = NSDirectionalEdgeInsetsMake(2.0, 0.0, 2.0, 0.0)
                baseForegroundColor = if (current == menu) UIColor.systemBlueColor else UIColor.labelColor
                background = UIBackgroundConfiguration.clearConfiguration().apply {
                    cornerRadius = 25.0
                    backgroundColor = if (current == menu) UIColor.labelColor.colorWithAlphaComponent(0.10)
                    else UIColor.clearColor
                }
            }
            button.setEnabled(enabled)
            button.setSelected(current == menu)
            button.accessibilityLabel = menu.label
        }
    }
}

private fun tabAvatar(bytes: ByteArray): UIImage? {
    val source = nativeAvatarImage(bytes) ?: return null
    val edge = 22.0
    val width = source.size.useContents { width }
    val height = source.size.useContents { height }
    if (width <= 0.0 || height <= 0.0) return null
    val scale = edge / minOf(width, height)
    val imageWidth = width * scale
    val imageHeight = height * scale
    UIGraphicsBeginImageContextWithOptions(CGSizeMake(edge, edge), false, 0.0)
    return try {
        UIBezierPath.bezierPathWithOvalInRect(CGRectMake(0.0, 0.0, edge, edge)).addClip()
        source.drawInRect(CGRectMake((edge - imageWidth) / 2, (edge - imageHeight) / 2, imageWidth, imageHeight))
        UIGraphicsGetImageFromCurrentImageContext()?.imageWithRenderingMode(UIImageRenderingMode.UIImageRenderingModeAlwaysOriginal)
    } finally {
        UIGraphicsEndImageContext()
    }
}

@Composable
internal actual fun PlatformSettingsRow(title: String, onClick: () -> Unit, destructive: Boolean) {
    val callback = rememberUpdatedState(onClick)
    val action = remember { ButtonAction { callback.value() } }
    UIKitView(
        modifier = Modifier.fillMaxWidth().height(52.dp),
        factory = {
            UIButton.buttonWithType(UIButtonTypeSystem).apply {
                contentHorizontalAlignment = UIControlContentHorizontalAlignmentLeft
                contentEdgeInsets = UIEdgeInsetsMake(0.0, 16.0, 0.0, 16.0)
                titleLabel?.font = UIFont.preferredFontForTextStyle(UIFontTextStyleBody)
                addTarget(action, NSSelectorFromString("invokeAction"), UIControlEventTouchUpInside)
            }
        },
        update = { button ->
            button.setTitle(title, UIControlStateNormal)
            button.setTitleColor(if (destructive) UIColor.systemRedColor else UIColor.labelColor, UIControlStateNormal)
        },
    )
}

private class ProfileSheetDelegate(val dismiss: () -> Unit) :
    NSObject(), UIAdaptivePresentationControllerDelegateProtocol {
    override fun presentationControllerDidDismiss(presentationController: UIPresentationController) = dismiss()
}

@Composable
internal actual fun PlatformProfileSheet(
    title: String,
    dismissEnabled: Boolean,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    val body = rememberUpdatedState(content)
    val dismiss = rememberUpdatedState(onDismiss)
    val allowDismiss = rememberUpdatedState(dismissEnabled)
    val action = remember { ButtonAction { if (allowDismiss.value) dismiss.value() } }
    val delegate = remember { ProfileSheetDelegate { dismiss.value() } }
    val hosting = remember { ComposeUIViewController { body.value() } }
    val sheetContent = remember {
        UIViewController().apply {
            addChildViewController(hosting)
            val hostedView = hosting.view
            hostedView.translatesAutoresizingMaskIntoConstraints = false
            view.addSubview(hostedView)
            NSLayoutConstraint.activateConstraints(
                listOf(
                    hostedView.leadingAnchor.constraintEqualToAnchor(view.leadingAnchor),
                    hostedView.trailingAnchor.constraintEqualToAnchor(view.trailingAnchor),
                    hostedView.topAnchor.constraintEqualToAnchor(view.safeAreaLayoutGuide.topAnchor),
                    hostedView.bottomAnchor.constraintEqualToAnchor(view.bottomAnchor),
                ),
            )
            hosting.didMoveToParentViewController(this)
        }
    }
    val navigation = remember {
        UINavigationController(rootViewController = sheetContent).apply {
            modalPresentationStyle = UIModalPresentationPageSheet
        }
    }

    SideEffect {
        sheetContent.title = title
        sheetContent.navigationItem.rightBarButtonItem = UIBarButtonItem(
            barButtonSystemItem = UIBarButtonSystemItem.UIBarButtonSystemItemDone,
            target = action,
            action = NSSelectorFromString("invokeAction"),
        ).apply {
            accessibilityLabel = "Закрыть профиль"
            setEnabled(dismissEnabled)
        }
        navigation.modalInPresentation = !dismissEnabled
    }

    DisposableEffect(navigation) {
        val root = UIApplication.sharedApplication.keyWindow?.rootViewController
        var presenter = root
        while (presenter?.presentedViewController != null) presenter = presenter.presentedViewController
        presenter?.view?.endEditing(true)
        navigation.presentationController?.delegate = delegate
        presenter?.presentViewController(navigation, animated = true, completion = null)
        onDispose {
            if (navigation.presentingViewController != null && !navigation.isBeingDismissed()) {
                navigation.dismissViewControllerAnimated(true, completion = null)
            }
        }
    }
}

@Composable
internal actual fun PlatformConversationHeader(
    title: String,
    subtitle: String?,
    avatarId: String?,
    group: Boolean,
    onBack: (() -> Unit)?,
    onTitle: (() -> Unit)?,
    onSettings: (() -> Unit)?,
) {
    val back = rememberUpdatedState(onBack)
    val profile = rememberUpdatedState(onTitle)
    val settings = rememberUpdatedState(onSettings)
    val backAction = remember { ButtonAction { back.value?.invoke() } }
    val profileAction = remember { ButtonAction { profile.value?.invoke() } }
    val settingsAction = remember { ButtonAction { settings.value?.invoke() } }
    val avatarApi = LocalAvatarApi.current
    val avatar by produceState<UIImage?>(null, avatarId, avatarApi?.avatarRevision) {
        try {
            value = avatarId?.let { avatarApi?.avatar(it, group) }?.let(::tabAvatar)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // The profile remains available without the photo.
        }
    }
    UIKitView(
        modifier = Modifier.fillMaxWidth().height(54.dp),
        factory = {
            UINavigationBar().apply {
                val style = UINavigationBarAppearance().apply {
                    configureWithOpaqueBackground()
                    backgroundColor = UIColor.systemGroupedBackgroundColor
                    shadowColor = UIColor.clearColor
                }
                standardAppearance = style
                scrollEdgeAppearance = style
                pushNavigationItem(UINavigationItem(title = ""), animated = false)
            }
        },
        update = { bar ->
            bar.topItem?.apply {
                leftBarButtonItem = UIBarButtonItem(
                    image = UIImage.systemImageNamed("chevron.backward"),
                    style = UIBarButtonItemStyle.UIBarButtonItemStylePlain,
                    target = backAction,
                    action = NSSelectorFromString("invokeAction"),
                ).apply {
                    accessibilityLabel = "Назад"
                    setEnabled(onBack != null)
                }
                rightBarButtonItem = onSettings?.let {
                    UIBarButtonItem(
                        image = UIImage.systemImageNamed("gearshape"),
                        style = UIBarButtonItemStyle.UIBarButtonItemStylePlain,
                        target = settingsAction,
                        action = NSSelectorFromString("invokeAction"),
                    ).apply { accessibilityLabel = "Настройки группы" }
                }
                if (onTitle == null) {
                    setTitle(title)
                    titleView = null
                } else {
                    val titleButton = (titleView as? UIButton) ?: UIButton.buttonWithType(UIButtonTypeSystem).apply {
                        addTarget(profileAction, NSSelectorFromString("invokeAction"), UIControlEventTouchUpInside)
                    }
                    titleButton.configuration = UIButtonConfiguration.plainButtonConfiguration().apply {
                        attributedTitle = NSAttributedString.create(
                            string = title,
                            attributes = mapOf(NSFontAttributeName to UIFont.boldSystemFontOfSize(17.0)),
                        )
                        this.subtitle = subtitle
                        image = avatar ?: UIImage.systemImageNamed(if (group) "person.2.circle" else "person.crop.circle")
                        imagePadding = 7.0
                        contentInsets = NSDirectionalEdgeInsetsMake(1.0, 4.0, 1.0, 4.0)
                        baseForegroundColor = UIColor.labelColor
                    }
                    titleButton.titleLabel?.lineBreakMode = NSLineBreakByTruncatingTail
                    titleButton.accessibilityLabel = if (group) "$title, о группе" else "$title, профиль"
                    titleView = titleButton
                }
            }
        },
    )
}
