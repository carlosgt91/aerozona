package com.carlosgt.atak.aerozona;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.carlosgt.atak.aerozona.net.Http;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.nio.file.Files;

public class CacheTest {

    @Rule
    public final TemporaryFolder dir = new TemporaryFolder();

    /** What a device that died mid-write leaves: it must be downloaded again, not trusted. */
    @Test
    public void anEmptyFileIsNotAStoredDownload() throws Exception {
        final File f = dir.newFile("uas_notam.json.gz");
        assertFalse(Http.stored(f));
        assertTrue(EnaireNotamFeed.stale(dir.getRoot()));
        Files.write(f.toPath(), new byte[] { 1 });
        assertTrue(Http.stored(f));
        assertFalse(EnaireNotamFeed.stale(dir.getRoot()));
    }

    @Test
    public void replaceKeepsTheContent() throws Exception {
        final File from = dir.newFile("a.tmp"), to = dir.newFile("a");
        Files.write(from.toPath(), new byte[] { 1, 2, 3 });
        Http.replace(from, to);
        assertArrayEquals(new byte[] { 1, 2, 3 }, Files.readAllBytes(to.toPath()));
        assertEquals(false, from.exists());
    }
}
