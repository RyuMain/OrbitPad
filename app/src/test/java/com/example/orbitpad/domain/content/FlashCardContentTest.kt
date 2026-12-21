package com.example.orbitpad.domain.content

import com.example.orbitpad.data.storage.CapsuleContentMapper
import com.example.orbitpad.data.storage.NoteMediaDirs
import com.example.orbitpad.domain.model.NoteTemplate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FlashCardContentTest {

    @Test
    fun roundTripsCardsAndStyles() {
        val doc = FlashCardDoc(
            cards = listOf(
                FlashCard(front = "Hola", back = "Hello", style = FlashCardStyle(themeKey = "nebula", italic = true)),
                FlashCard(front = "Adiós", style = FlashCardStyle(backgroundArgb = 0xFF1F2747, textSize = FlashTextSize.LARGE)),
            ),
        )
        assertEquals(doc, FlashCardCodec.decode(FlashCardCodec.encode(doc)))
    }

    @Test
    fun blankOrBrokenContentGivesOneEmptyCard() {
        assertEquals(1, FlashCardCodec.decode("").cards.size)
        assertEquals(1, FlashCardCodec.decode("{not json").cards.size)
    }

    @Test
    fun bodyListsFrontAndBack() {
        val cards = listOf(FlashCard(front = "Sun", back = "Star"), FlashCard(), FlashCard(front = "Moon"))
        assertEquals("Sun — Star\nMoon", FlashCardCodec.body(cards))
    }

    @Test
    fun backupsCarryPhotosPortably() {
        val filesDir = File("/data/user/0/app/files")
        val photo = File(NoteMediaDirs.dirFor(filesDir, 7), "abc.img").absolutePath
        val raw = FlashCardCodec.encode(FlashCardDoc(cards = listOf(FlashCard(front = "A", style = FlashCardStyle(photoPath = photo)))))

        val packed = CapsuleContentMapper.packContent(NoteTemplate.FLASH_CARDS.key, raw, 7, filesDir)
        assertTrue(packed.contains(CapsuleContentMapper.NOTE_MEDIA_PREFIX + "abc.img"))

        val restored = CapsuleContentMapper.unpackContent(NoteTemplate.FLASH_CARDS.key, packed, 42, filesDir)
        val restoredPath = FlashCardCodec.decode(restored).cards.single().style.photoPath
        assertEquals(File(NoteMediaDirs.dirFor(filesDir, 42), "abc.img").absolutePath, restoredPath)
    }
}
