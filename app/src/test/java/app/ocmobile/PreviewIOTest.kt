package app.ocmobile

import app.ocmobile.data.copyPreview
import app.ocmobile.data.isPreviewPathAllowed
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

class PreviewIOTest {
    @Test fun copiesOnlyAdvertisedLength() {
        val bytes = ByteArray(150_000) { (it % 251).toByte() }
        val out = ByteArrayOutputStream()
        copyPreview(ByteArrayInputStream(bytes), out, 70_000)
        assertArrayEquals(bytes.copyOf(70_000), out.toByteArray())
    }

    @Test fun handlesEmptyAndShortFiles() {
        val out = ByteArrayOutputStream()
        copyPreview(ByteArrayInputStream(byteArrayOf(1, 2)), out, 0)
        assertArrayEquals(byteArrayOf(), out.toByteArray())
        copyPreview(ByteArrayInputStream(byteArrayOf(1, 2)), out, 8)
        assertArrayEquals(byteArrayOf(1, 2), out.toByteArray())
    }
    @Test fun resolvedPathsMustStayInPublicRootOrTmp() {
        val root = File("/data/rootfs")
        assertTrue(isPreviewPathAllowed(root, File("/data/rootfs/root/project/index.html")))
        assertTrue(isPreviewPathAllowed(root, File("/data/rootfs/tmp/image.png")))
        assertFalse(isPreviewPathAllowed(root, File("/data/rootfs/root/.local/auth.json")))
        assertFalse(isPreviewPathAllowed(root, File("/data/rootfs-other/root/file")))
        assertFalse(isPreviewPathAllowed(root, File("/data/rootfs/etc/passwd")))
    }
}
