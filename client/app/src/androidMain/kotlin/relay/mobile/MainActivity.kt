package relay.mobile

import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        val config = packageManager.getApplicationInfo(packageName, PackageManager.GET_META_DATA).metaData
        val users = requireNotNull(config.getString("relay.users.url"))
        val chats = requireNotNull(config.getString("relay.chats.url"))
        setContent { RelayApp(users, chats) }
    }
}
