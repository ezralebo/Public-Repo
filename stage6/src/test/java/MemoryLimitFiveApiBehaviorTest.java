
import edu.yu.cs.com1320.project.stage6.DocumentStore;
import edu.yu.cs.com1320.project.stage6.DocumentStore.DocumentFormat;
import edu.yu.cs.com1320.project.stage6.impl.DocumentStoreImpl;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class MemoryLimitFiveApiBehaviorTest {

    @TempDir
    File tempDir;

    private DocumentStore store;
    private URI[] uris;              // uris[0] .. uris[9]

    /* ---------- helpers ---------- */
    private static InputStream txt(String s) {
        return new ByteArrayInputStream(s.getBytes(StandardCharsets.UTF_8));
    }
    private static File jsonPath(File baseDir, URI uri) {
        String host = uri.getHost();
        String path = uri.getPath().startsWith("/") ? uri.getPath().substring(1) : uri.getPath();
        File f = new File(baseDir, host);
        String[] parts = path.split("/");
        for (int i = 0; i < parts.length - 1; i++) f = new File(f, parts[i]);
        return new File(f, parts[parts.length - 1] + ".json");
    }

    /* ---------- common setup per test ---------- */
    @BeforeEach
    void setUp() throws Exception {
        store = new DocumentStoreImpl(tempDir);
        uris  = new URI[10];
        for (int i = 0; i < 10; i++) {
            uris[i] = URI.create("http://doc/" + (i + 1));
            store.put(txt("doc" + (i + 1)), uris[i], DocumentFormat.TXT);
        }
        store.setMaxDocumentCount(5);           // evicts docs 1-5 (index 0-4)
        // sanity:
        for (int i = 0; i < 5; i++)  assertTrue(jsonPath(tempDir, uris[i]).exists());
        for (int i = 5; i < 10; i++) assertFalse(jsonPath(tempDir, uris[i]).exists());
    }

    /* ===================================================== */
    @Test
    void setMetadataBringsDocInAndEvictsLru() throws Exception {
        // target = uri1 (index 0, currently on disk)
        store.setMetadata(uris[0], "author", "alice");

        // uri1 JSON deleted
        assertFalse(jsonPath(tempDir, uris[0]).exists());

        // previous LRU in RAM was uri6 (index 5) → now on disk
        assertTrue(jsonPath(tempDir, uris[5]).exists());
    }

    /* ===================================================== */
    @Test
    void getMetadataBringsDocInAndEvictsLru() throws Exception {
        store.getMetadata(uris[1], "nonexistent");   // uri2 comes to RAM

        assertFalse(jsonPath(tempDir, uris[1]).exists()); // file gone
        assertTrue (jsonPath(tempDir, uris[5]).exists()); // uri6 evicted
    }

    /* ===================================================== */
    @Test
    void getBringsDocInAndEvictsLru() throws IOException {
        assertEquals("doc3", store.get(uris[2]).getDocumentTxt());

        assertFalse(jsonPath(tempDir, uris[2]).exists()); // now in RAM
        assertTrue (jsonPath(tempDir, uris[5]).exists()); // uri6 became LRU
    }

    /* ===================================================== */
    @Test
    void putReplacingDiskVersionBringsDocInAndEvictsLru() throws Exception {
        store.put(txt("doc1-new"), uris[0], DocumentFormat.TXT); // replaces disked doc1
        System.out.println("URI 0 (replaced) on disk? " + jsonPath(tempDir, uris[0]).exists());
        System.out.println("URI 5 (should be evicted) on disk? " + jsonPath(tempDir, uris[5]).exists());
        System.out.println("URI 6 on disk? " + jsonPath(tempDir, uris[6]).exists());

        assertFalse(jsonPath(tempDir, uris[0]).exists()); // new version in RAM
        assertTrue (jsonPath(tempDir, uris[5]).exists()); // uri6 pushed out
        assertEquals("doc1-new", store.get(uris[0]).getDocumentTxt());
    }

    /* ===================================================== */
    @Test
    void deleteFreesMemoryNoEvictionNeeded() throws IOException {
        store.delete(uris[8]);                    // uri9 was in RAM

        // memory count already 4 → no eviction or deserialization occurs
        assertNull(store.get(uris[8]));
        // still only docs 1-5 & 6 or 7 on disk, verify uri8 JSON not present
        assertFalse(jsonPath(tempDir, uris[8]).exists());
    }

    @Test
    void searchBringsMatchingDocInAndEvictsLru() throws IOException {
        store.setMetadata(uris[1], "tag", "alpha"); // index 1 = doc2
        store.setMetadata(uris[6], "tag", "beta");  // index 6 = doc7

        // Ensure doc2 is on disk, doc7 in RAM
        assertFalse(jsonPath(tempDir, uris[1]).exists());
        assertTrue(jsonPath(tempDir, uris[5]).exists());
        assertFalse(jsonPath(tempDir, uris[6]).exists());

        var results = store.search("doc2");  // Matches doc2 only

        assertEquals(1, results.size());
        assertEquals("doc2", results.get(0).getDocumentTxt());

        // doc2 was on disk → should now be in RAM
        assertFalse(jsonPath(tempDir, uris[1]).exists());
        // doc6 was LRU → now evicted
        assertTrue(jsonPath(tempDir, uris[5]).exists());
    }

    @Test
    void searchByPrefixBringsDocInAndEvictsLru() throws IOException {
        store.setMetadata(uris[2], "tag", "alpha"); // doc3
        store.setMetadata(uris[7], "tag", "beta");  // doc8

        assertFalse(jsonPath(tempDir, uris[2]).exists());
        assertTrue(jsonPath(tempDir, uris[5]).exists());
        assertFalse(jsonPath(tempDir, uris[7]).exists());

        var results = store.searchByPrefix("doc3");

        assertEquals(1, results.size());
        assertEquals("doc3", results.get(0).getDocumentTxt());

        assertFalse(jsonPath(tempDir, uris[2]).exists()); // now in RAM
        assertTrue(jsonPath(tempDir, uris[5]).exists());  // LRU evicted
    }

    @Test
    void searchByMetadataBringsDocInAndEvictsLru() throws IOException {
        store.setMetadata(uris[0], "topic", "history"); // doc1
        store.setMetadata(uris[8], "topic", "science"); // doc9
        HashMap<String, String> test = new HashMap<>();
        test.put("topic", "history");
        var results = store.searchByMetadata(test);

        assertEquals(1, results.size());
        assertEquals("doc1", results.get(0).getDocumentTxt());

        assertFalse(jsonPath(tempDir, uris[0]).exists());
        assertTrue(jsonPath(tempDir, uris[5]).exists());
    }

    @Test
    void searchByPrefixAndMetadataBringsDocInAndEvictsLru() throws IOException {
        store.setMetadata(uris[3], "group", "x"); // doc4
        store.setMetadata(uris[9], "group", "x"); // doc10
        HashMap<String, String> test = new HashMap<>();
        test.put("group", "x");

        var results = store.searchByPrefixAndMetadata("doc4", test);

        assertEquals(1, results.size());
        assertEquals("doc4", results.get(0).getDocumentTxt());

        assertFalse(jsonPath(tempDir, uris[3]).exists());
        assertTrue(jsonPath(tempDir, uris[5]).exists());
    }

    @Test
    void searchByKeywordAndMetadataBringsDocInAndEvictsLru() throws IOException {
        store.setMetadata(uris[4], "author", "bob"); // doc5
        store.setMetadata(uris[7], "author", "carol"); // doc8
        HashMap<String, String> test = new HashMap<>();
        test.put("author", "bob");

        var results = store.searchByKeywordAndMetadata("doc5", test);

        assertEquals(1, results.size());
        assertEquals("doc5", results.get(0).getDocumentTxt());

        assertFalse(jsonPath(tempDir, uris[4]).exists());
        assertTrue(jsonPath(tempDir, uris[5]).exists());
    }

    @Test
    void deleteAllByKeywordRemovesMatchingDocsFromRamAndDisk() throws IOException {
        var deleted = store.deleteAll("doc1");
        assertEquals(1, deleted.size());
        assertNull(store.get(uris[0]));
        assertTrue(jsonPath(tempDir, uris[0]).exists() == false); // file deleted
    }

    @Test
    void deleteAllByPrefixRemovesMultipleMatchingDocs() throws IOException {


        var deleted = store.deleteAllWithPrefix("doc");
        assertTrue(deleted.size() == 10);
        for (URI uri : deleted) {
            assertNull(store.get(uri));
            assertFalse(jsonPath(tempDir, uri).exists());
        }
    }

    @Test
    void deleteAllWithMetadataRemovesMatchingDocs() throws IOException {
        store.setMetadata(uris[0], "tag", "zeta"); // doc0
        store.setMetadata(uris[4], "tag", "zeta"); // doc4
        HashMap<String, String> test = new HashMap<>();
        test.put("tag", "zeta");

        var deleted = store.deleteAllWithMetadata(test);
        assertEquals(Set.of(uris[0], uris[4]), deleted);
        for (URI uri : deleted) {
            assertNull(store.get(uri));
            assertFalse(jsonPath(tempDir, uri).exists());
        }
    }

    @Test
    void deleteAllWithKeywordAndMetadataRemovesCorrectSubset() throws IOException {
        store.setMetadata(uris[0], "color", "blue"); // doc1
        store.setMetadata(uris[2], "color", "blue"); // doc2
        store.setMetadata(uris[3], "color", "green"); // doc3
        HashMap<String, String> test = new HashMap<>();
        test.put("color", "blue");
        var deleted = store.deleteAllWithKeywordAndMetadata("doc1", test);
        assertEquals(Set.of(uris[0]), deleted);
        assertNull(store.get(uris[0]));
        assertFalse(jsonPath(tempDir, uris[0]).exists());
        assertNotNull(store.get(uris[2])); // Not deleted
        assertNotNull(store.get(uris[3]));
    }

    @Test
    void deleteAllWithPrefixAndMetadataRemovesCorrectSubset() throws IOException {
        store.setMetadata(uris[6], "role", "admin"); // doc6
        store.setMetadata(uris[7], "role", "admin"); // doc7
        store.setMetadata(uris[8], "role", "user");  // doc8
        HashMap<String, String> test = new HashMap<>();
        test.put("role", "admin");
        var deleted = store.deleteAllWithPrefixAndMetadata("doc", test);
        assertEquals(Set.of(uris[6], uris[7]), deleted);
        assertNull(store.get(uris[6]));
        assertNull(store.get(uris[7]));
        assertFalse(jsonPath(tempDir, uris[6]).exists());
        assertFalse(jsonPath(tempDir, uris[7]).exists());
        assertNotNull(store.get(uris[8]));
    }
}
