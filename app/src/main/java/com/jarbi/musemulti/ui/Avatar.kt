package com.jarbi.musemulti.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import com.jarbi.musemulti.data.Account
import com.jarbi.musemulti.data.AccountStore
import com.jarbi.musemulti.data.AccountTints

/**
 * Account avatar: the account's custom photo when one is set and the
 * file still decodes, otherwise the two-letter initials on the slot's
 * tint. Never crashes on a missing or corrupt file — it just falls
 * back to initials.
 */
@Composable
fun AccountAvatar(
    account: Account,
    store: AccountStore,
    size: Dp,
    cornerRadius: Dp,
    fontSize: Int = 20,
) {
    val tint = AccountTints.TINTS[account.tint % AccountTints.TINTS.size]
    val context = LocalContext.current
    // remember(account) re-runs when the account object is reloaded
    // (new photo picked, photo removed, rename) — the file itself is
    // read fresh from disk each time.
    val bitmap = remember(account) {
        store.loadAvatarBitmap(context, account.avatarPath)
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = account.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(cornerRadius)),
        )
    } else {
        Box(
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(cornerRadius))
                .background(Color(tint.background)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = account.initials,
                fontSize = fontSize.sp,
                fontWeight = FontWeight.Bold,
                color = Color(tint.foreground),
            )
        }
    }
}
