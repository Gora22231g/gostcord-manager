// Modified by Gorik, 2026 (gostcord fork)
// Copyright (c) 2026 Gorik
package app.revenge.manager.ui.widgets

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import app.revenge.manager.BuildConfig
import app.revenge.manager.R
import app.revenge.manager.utils.DiscordVersion

@Composable
fun AppIcon(
    customIcon: Boolean,
    releaseChannel: DiscordVersion.Type,
    modifier: Modifier = Modifier
) {
    if (customIcon) {
        // gostcord uses the project logo. The manager's own launcher icon is
        // intentionally left as upstream.
        Image(
            painter = painterResource(id = R.drawable.gostcord_logo),
            contentDescription = null,
            modifier = modifier
                .clip(CircleShape)
                .background(Color(BuildConfig.MODDED_APP_ICON_BACKGROUND))
        )
        return
    }

    val iconColor = remember(releaseChannel) {
        when {
            releaseChannel == DiscordVersion.Type.ALPHA -> Color(BuildConfig.MODDED_APP_ICON_ALPHA)
            else -> Color(BuildConfig.MODDED_APP_ICON_OTHER)
        }
    }

    Image(
        painter = painterResource(id = R.drawable.ic_discord_icon),
        contentDescription = null,
        modifier = modifier
            .clip(CircleShape)
            .background(iconColor)
    )
}