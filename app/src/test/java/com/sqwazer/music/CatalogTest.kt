package com.sqwazer.music

import org.junit.Assert.*
import org.junit.Test

class CatalogTest {
    @Test fun offlineMatchingUsesArtistTitleAndAlbum() {
        assertEquals(listOf(originals.first()), originals.matching(" НОЧНОЙ   originals "))
        assertEquals(originals, originals.matching("заката"))
        assertTrue(originals.matching("не найдено").isEmpty())
    }

    @Test fun queueKeepsOrderAndRepeatedEntriesAfterRestart() {
        val songs = listOf(originals[2], Track("content://media/1","Море","Тест",60001),originals[2])
        assertEquals(songs,readTracks(songs.jsonArray().toString()))
        assertEquals(emptyList<Track>(),readTracks("oops"))
    }

    @Test fun historyKeepsOneCopyOfLastPlayedTrack() {
        val history = originals.withFirst(originals.last()).withFirst(originals.last())
        assertEquals(originals.size,history.size)
        assertEquals(originals.last(),history.first())
    }

    @Test fun publicStreamsOnly() {
        val data = """{"data":[
          {"id":"A23","title":"Rain","user":{"name":"Artist"},"duration":62,"is_streamable":true,
            "artwork":{"480x480":"https://example.org/a.jpg"},"permalink":"/artist/rain"},
          {"id":"A23","title":"Rain"},
          {"id":"B44","title":"Private","is_stream_gated":true},
          {"id":"F12","title":"Hidden","is_unlisted":true},
          {"id":"Z","title":"No audio","is_streamable":false},
          {"id":"T","title":"Locked","access":{"stream":false}},
          {"id":"X","title":"Locked","stream_conditions":{"purchase":{}}},
          {"id":"../x","title":"Invalid id"}
        ]}"""
        val result = Audius.parse(data).single()
        assertEquals(62000L,result.ms)
        assertEquals("Artist",result.artist)
        assertEquals("https://audius.co/artist/rain",result.link)
        assertEquals("https://api.audius.co/v1/tracks/A23/stream?app_name=SqMusic",result.uri)
        assertEquals(result,readTracks(listOf(result).jsonArray().toString()).single())
    }

    @Test fun russianCountsAndTime() {
        assertEquals("11 треков",countLabel(11))
        assertEquals("21 трек",countLabel(21))
        assertEquals("104 трека",countLabel(104))
        assertEquals("0:00",clock(-1))
        assertEquals("1:01",clock(61001))
        assertEquals("1:01:02",clock(3662000))
    }
}
