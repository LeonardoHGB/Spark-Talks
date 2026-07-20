package com.stalks.presence

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PresenceTest {

    @Test
    fun `baseName extrai o executavel sem caminho nem extensao`() {
        assertEquals("valorant-win64-shipping", ProcessActivityDetector.baseName("C:\\Games\\VALORANT-Win64-Shipping.exe"))
        assertEquals("zoom", ProcessActivityDetector.baseName("/usr/bin/Zoom.exe"))
        assertEquals("", ProcessActivityDetector.baseName(null))
    }

    @Test
    fun `match prioriza reuniao sobre jogo`() {
        val a = ProcessActivityDetector.match(listOf("C:\\x\\valorant.exe", "C:\\y\\zoom.exe"))
        assertEquals(StalksActivity.Kind.MEETING, a.kind)
        assertEquals("Zoom", a.app)
    }

    @Test
    fun `match reconhece jogo e vazio`() {
        assertEquals("VALORANT", ProcessActivityDetector.match(listOf("valorant.exe")).app)
        assertTrue(ProcessActivityDetector.match(emptyList()).isEmpty)
        assertTrue(ProcessActivityDetector.match(listOf("desconhecido.exe")).isEmpty)
    }

    @Test
    fun `spotify parse extrai artista e musica`() {
        val t = SpotifyNowPlaying.parse("Daft Punk - Get Lucky")!!
        assertEquals("Daft Punk", t.artist)
        assertEquals("Get Lucky", t.title)
    }

    @Test
    fun `spotify parse ignora estados ociosos`() {
        assertNull(SpotifyNowPlaying.parse("Spotify"))
        assertNull(SpotifyNowPlaying.parse("Spotify Premium"))
        assertNull(SpotifyNowPlaying.parse("Advertisement"))
        assertNull(SpotifyNowPlaying.parse("SemSeparador"))
        assertNull(SpotifyNowPlaying.parse(null))
    }

    @Test
    fun `display formata cada tipo`() {
        assertEquals("Jogando VALORANT", StalksActivity(StalksActivity.Kind.PLAYING, "VALORANT").display())
        assertEquals("Em reunião — Zoom", StalksActivity(StalksActivity.Kind.MEETING, "Zoom").display())
        assertEquals("Ouvindo Daft Punk - Get Lucky", StalksActivity(StalksActivity.Kind.LISTENING, "Daft Punk - Get Lucky").display())
        assertNull(StalksActivity.EMPTY.display())
        assertTrue(StalksActivity.EMPTY.isEmpty)
    }
}
