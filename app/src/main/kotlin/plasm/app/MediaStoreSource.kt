package plasm.app

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore.Audio.Media
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import plasm.Source
import plasm.Stream
import plasm.Track

/** Music on the phone, with the real tags from Android's media library. */
class MediaStoreSource(private val context: Context) : Source {
    override val id = "local"
    override val name = "Pe telefon"

    override suspend fun search(query: String): List<Track> = withContext(Dispatchers.IO) {
        val like = "%$query%"
        val columns = arrayOf(Media._ID, Media.TITLE, Media.ARTIST, Media.DURATION)
        context.contentResolver.query(
            Media.EXTERNAL_CONTENT_URI,
            columns,
            "${Media.IS_MUSIC} != 0 AND (${Media.TITLE} LIKE ? OR ${Media.ARTIST} LIKE ?)",
            arrayOf(like, like),
            Media.TITLE,
        )?.use { c ->
            buildList {
                while (c.moveToNext()) {
                    val artist = c.getString(2).orEmpty().takeUnless { it == "<unknown>" }.orEmpty()
                    add(Track(id, c.getLong(0).toString(), c.getString(1).orEmpty(), artist, (c.getLong(3) / 1000).toInt()))
                }
            }
        }.orEmpty()
    }

    override suspend fun streams(trackId: String): List<Stream> {
        val uri = ContentUris.withAppendedId(Media.EXTERNAL_CONTENT_URI, trackId.toLong())
        return listOf(Stream(uri.toString(), Int.MAX_VALUE, "local"))
    }
}
