package ly.img.editor.base.ui

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import java.io.FileNotFoundException

@RunWith(AndroidJUnit4::class)
class CopyCaptureToMediaStoreTest {
    @Test
    fun aFailedCopyReturnsNullWhenTheGalleryRowIsAlreadyGone() {
        Robolectric.setupContentProvider(RemovesTheGalleryRowsAndFails::class.java, AUTHORITY)
        val context = ApplicationProvider.getApplicationContext<Context>()

        assertNull(copyCaptureToMediaStore(context, Uri.parse("content://$AUTHORITY/capture.jpg"), isVideo = false))
    }

    /**
     * A capture whose read fails after the gallery rows are gone, so the delete of the new row finds no row. Robolectric's
     * MediaStore then throws, as a device can.
     */
    class RemovesTheGalleryRowsAndFails : ContentProvider() {
        override fun openFile(
            uri: Uri,
            mode: String,
        ): ParcelFileDescriptor {
            val resolver = checkNotNull(context).contentResolver
            val images = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val ids = resolver.query(images, arrayOf(MediaStore.MediaColumns._ID), null, null, null)!!.use { cursor ->
                generateSequence { if (cursor.moveToNext()) cursor.getLong(0) else null }.toList()
            }
            ids.forEach { resolver.delete(Uri.withAppendedPath(images, it.toString()), null, null) }
            throw FileNotFoundException("The capture is gone.")
        }

        override fun onCreate() = true

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?,
        ): Cursor? = null

        override fun getType(uri: Uri) = "image/jpeg"

        override fun insert(
            uri: Uri,
            values: ContentValues?,
        ): Uri? = null

        override fun delete(
            uri: Uri,
            selection: String?,
            selectionArgs: Array<out String>?,
        ) = 0

        override fun update(
            uri: Uri,
            values: ContentValues?,
            selection: String?,
            selectionArgs: Array<out String>?,
        ) = 0
    }

    private companion object {
        const val AUTHORITY = "ly.img.editor.base.test.capture"
    }
}
