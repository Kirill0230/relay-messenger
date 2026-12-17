package relay.mobile

import androidx.compose.ui.window.ComposeUIViewController
import platform.Foundation.NSBundle
import platform.UIKit.UIViewController

fun MainViewController(): UIViewController {
    val bundle = NSBundle.mainBundle
    val users = bundle.objectForInfoDictionaryKey("RelayUsersURL") as? String
    val chats = bundle.objectForInfoDictionaryKey("RelayChatsURL") as? String
    return ComposeUIViewController {
        RelayApp(users ?: "http://127.0.0.1:8081", chats ?: "http://127.0.0.1:8080")
    }
}
