package com.seerflix.tv.core.tv

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.tvprovider.media.tv.ChannelLogoUtils
import androidx.tvprovider.media.tv.TvContractCompat
import com.seerflix.tv.R

/** The launcher's rows (TvProvider), and the calls that need more than its content URIs. */
internal interface LauncherProvider {
    fun query(uri: Uri, projection: Array<String>): Cursor?
    fun insert(uri: Uri, values: ContentValues): Uri?
    fun bulkInsert(uri: Uri, values: Array<ContentValues>)
    fun update(uri: Uri, values: ContentValues)
    fun delete(uri: Uri)
    fun requestBrowsable(channelId: Long)

    /** Stores the app icon as the channel's logo, unless it already has one. */
    fun ensureChannelLogo(channelId: Long)
}

internal class AndroidLauncherProvider(private val context: Context) : LauncherProvider {
    private val resolver get() = context.contentResolver

    override fun query(uri: Uri, projection: Array<String>): Cursor? =
        resolver.query(uri, projection, null, null, null)

    override fun insert(uri: Uri, values: ContentValues): Uri? = resolver.insert(uri, values)

    override fun bulkInsert(uri: Uri, values: Array<ContentValues>) {
        resolver.bulkInsert(uri, values)
    }

    override fun update(uri: Uri, values: ContentValues) {
        resolver.update(uri, values, null, null)
    }

    override fun delete(uri: Uri) {
        resolver.delete(uri, null, null)
    }

    override fun requestBrowsable(channelId: Long) = TvContractCompat.requestChannelBrowsable(context, channelId)

    override fun ensureChannelLogo(channelId: Long) {
        if (ChannelLogoUtils.loadChannelLogo(context, channelId) != null) return
        val icon = ContextCompat.getDrawable(context, R.mipmap.ic_launcher) ?: return
        ChannelLogoUtils.storeChannelLogo(context, channelId, icon.toBitmap(LOGO_SIZE_PX, LOGO_SIZE_PX))
    }

    private companion object {
        /** 80 dp, the size the launcher shows, at the density of a 4K TV. */
        const val LOGO_SIZE_PX = 320
    }
}
