package com.example.orbitpad.data.storage

import com.example.orbitpad.domain.content.ImageBlock
import com.example.orbitpad.domain.content.NoteContentCodec
import com.example.orbitpad.domain.content.StandardDoc
import com.example.orbitpad.domain.content.TextBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CapsuleModelsTest {

    @Test
    fun `pack and unpack standard images remaps absolute device paths across devices`() {
        val oldFilesDir = File("/data/user/0/com.example.orbitpad/old_files")
        val newFilesDir = File("/data/user/0/com.example.orbitpad/new_files")
        val noteId = 42L
        val oldImagePath = File(NoteMediaDirs.dirFor(oldFilesDir, noteId), "photo-123.img").absolutePath

        val originalDoc = StandardDoc(
            blocks = listOf(
                TextBlock(html = "<p>Hello</p>"),
                ImageBlock(path = oldImagePath),
            ),
        )
        val raw = NoteContentCodec.encodeStandard(originalDoc)

        val packed = CapsuleContentMapper.packStandardImages(raw, noteId, oldFilesDir)
        val packedDoc = NoteContentCodec.decodeStandard(packed)
        val packedImg = packedDoc.blocks.filterIsInstance<ImageBlock>().single()
        assertEquals("${CapsuleContentMapper.NOTE_MEDIA_PREFIX}photo-123.img", packedImg.path)

        val unpacked = CapsuleContentMapper.unpackStandardImages(packed, noteId, newFilesDir)
        val unpackedDoc = NoteContentCodec.decodeStandard(unpacked)
        val unpackedImg = unpackedDoc.blocks.filterIsInstance<ImageBlock>().single()
        assertEquals(
            File(NoteMediaDirs.dirFor(newFilesDir, noteId), "photo-123.img").absolutePath,
            unpackedImg.path,
        )
    }

    @Test
    fun `checklist templates keep their backup field name from before the rename`() {
        val settings = CapsuleSettings(checklistTemplates = "[]")
        val raw = NoteContentCodec.json.encodeToString(CapsuleSettings.serializer(), settings)
        assertTrue(raw, raw.contains("\"shoppingListTemplates\":\"[]\""))
        val older = """{"darkTheme":true,"shoppingListTemplates":"[1]"}"""
        assertEquals("[1]", NoteContentCodec.json.decodeFromString(CapsuleSettings.serializer(), older).checklistTemplates)
    }

    @Test
    fun `sanitizeFileName rejects traversal or nested separators`() {
        assertEquals("avatar.img", CapsuleContentMapper.sanitizeFileName("avatar.img"))
        assertNull(CapsuleContentMapper.sanitizeFileName("../secret"))
        assertNull(CapsuleContentMapper.sanitizeFileName("sub/file.img"))
        assertNull(CapsuleContentMapper.sanitizeFileName(""))
    }

    @Test
    fun `manifest json round-trips cleanly`() {
        val manifest = CapsuleManifest(
            exportedAt = 123456789L,
            profiles = listOf(CapsuleProfile(id = 1L, name = "Captain", avatarFileName = "a.img", createdAt = 100L)),
            notes = listOf(
                CapsuleNote(
                    id = 7L,
                    profileId = 1L,
                    template = "STANDARD",
                    title = "Log",
                    titleStyle = """{"bold":true,"font":"SERIF"}""",
                    body = "Body",
                    content = "{}",
                    wallpaperFileName = "preset:nebula",
                    createdAt = 100L,
                    updatedAt = 200L,
                ),
            ),
            settings = CapsuleSettings(
                darkTheme = true,
                activeProfileId = 1L,
                homeWallpaper = "preset:nebula",
                defaultTitleStyle = """{"underline":true}""",
            ),
        )
        val encoded = CapsuleContentMapper.json.encodeToString(manifest)
        val decoded = CapsuleContentMapper.json.decodeFromString<CapsuleManifest>(encoded)
        assertEquals(manifest, decoded)
        assertEquals("""{"bold":true,"font":"SERIF"}""", decoded.notes.single().titleStyle)
        assertEquals("preset:nebula", decoded.notes.single().wallpaperFileName)
        assertEquals("""{"underline":true}""", decoded.settings.defaultTitleStyle)
        assertTrue(decoded.notes.single().id == 7L)
    }

    @Test
    fun `legacy manifest without title style decodes with null defaults`() {
        val legacyJson = """
            {
              "exportedAt": 123456789,
              "profiles": [],
              "notes": [
                {
                  "id": 3,
                  "profileId": 1,
                  "template": "STANDARD",
                  "title": "Old note",
                  "body": "Body",
                  "content": "{}",
                  "createdAt": 100,
                  "updatedAt": 200
                }
              ],
              "settings": {
                "darkTheme": false,
                "activeProfileId": 1
              }
            }
        """.trimIndent()
        val decoded = CapsuleContentMapper.json.decodeFromString<CapsuleManifest>(legacyJson)
        assertNull(decoded.notes.single().titleStyle)
        assertNull(decoded.settings.defaultTitleStyle)
    }
}
