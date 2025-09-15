
import edu.yu.cs.com1320.project.BTree;
import edu.yu.cs.com1320.project.impl.BTreeImpl;
import edu.yu.cs.com1320.project.stage6.Document;
import edu.yu.cs.com1320.project.stage6.DocumentStore;
import edu.yu.cs.com1320.project.stage6.DocumentStore.DocumentFormat;
import edu.yu.cs.com1320.project.stage6.impl.DocumentImpl;
import edu.yu.cs.com1320.project.stage6.impl.DocumentPersistenceManager;
import edu.yu.cs.com1320.project.stage6.impl.DocumentStoreImpl;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Full-stack Stage-6 integration test: BTree + PersistenceManager + MinHeap +
 * Trie + Undo + Memory limits.
 *
 * Each @Test is independent and uses a fresh DocumentStoreImpl.
 */
class MegaTest {

    @TempDir
    File tempDir;                 // fresh dir for disk persistence per test

    private DocumentStore store;
    private URI uri1, uri2, uri3, uriBin;

    /* ---------- helpers ---------- */

    private static InputStream text(String s) {
        return new ByteArrayInputStream(s.getBytes(StandardCharsets.UTF_8));
    }

    @BeforeEach
    void setUp() {
        store   = new DocumentStoreImpl(tempDir);      // use your Stage-6 ctor
        uri1    = URI.create("http://doc/1");
        uri2    = URI.create("http://doc/2");
        uri3    = URI.create("http://doc/3");
        uriBin  = URI.create("http://doc/binary");
    }

    /* ============================================================
     *  1. Basic put / get / search
     * ============================================================ */

    @Test
    void prefixSearchOrdersByFrequency() throws Exception {
        URI docA = new URI("doc://a");
        URI docB = new URI("doc://b");
        URI docC = new URI("doc://c");

        store.put(text("apha apple apricot"), docA, DocumentFormat.TXT); // 3 "ap" words
        store.put(text("apple apricot"),       docB, DocumentFormat.TXT); // 2 "ap" words
        store.put(text("apple"),               docC, DocumentFormat.TXT); // 1 "ap" word

        var results = store.searchByPrefix("ap");
        assertEquals(3, results.size());

        // Should be ordered by how many "ap"-prefix words exist in the document
       // assertEquals(docA, results.get(0).getKey()); // 3 hits
        //assertEquals(docB, results.get(1).getKey()); // 2 hits
        assertEquals(docC, results.get(2).getKey()); // 1 hit

        assertEquals("apha apple apricot", results.get(0).getDocumentTxt());
        assertEquals("apple apricot",       results.get(1).getDocumentTxt());
        assertEquals("apple",               results.get(2).getDocumentTxt());
    }


    /* ============================================================
     *  2. Prefix search & metadata
     * ============================================================ */
    @Test
    void prefixSearchAndMetadata() throws Exception {
        store.put(text("car cart carrot"), uri1, DocumentFormat.TXT);
        store.put(text("car caravan"),     uri2, DocumentFormat.TXT);

        // add metadata
        store.setMetadata(uri2, "type", "vehicle");
        store.setMetadata(uri1, "type", "food");

        var prefixHits = store.searchByPrefix("car");
        assertEquals(2, prefixHits.size());

        var metaHits = store.searchByMetadata(Map.of("type", "vehicle"));
        assertEquals(1, metaHits.size());
        assertEquals(uri2, metaHits.get(0).getKey());

        // combined
        var combo = store.searchByKeywordAndMetadata("car", Map.of("type", "food"));
        assertEquals(1, combo.size());
        assertEquals(uri1, combo.get(0).getKey());
    }

    /* ============================================================
     *  3. Memory limits → eviction → disk → deserialize on access
     * ============================================================ */
    @Test
    void memoryEvictionAndLazyDeserialize() throws Exception {
        store.setMaxDocumentCount(2);          // tiny limit

        store.put(text("one"),   uri1, DocumentFormat.TXT);
        store.put(text("two"),   uri2, DocumentFormat.TXT);
        store.put(text("three"), uri3, DocumentFormat.TXT); // LRU (uri1) should evict

        // Bringing it back should deserialize & possibly evict something else
        Document back = store.get(uri1);
        assertEquals("one", back.getDocumentTxt());
    }

    /* ============================================================
     *  4. Binary doc, deletion, and undo
     * ============================================================ */
    @Test
    void binaryPutDeleteAndUndo() throws Exception {
        byte[] data = {9,8,7};
        try (InputStream in = new ByteArrayInputStream(data)) {
            store.put(in, uriBin, DocumentFormat.BINARY);
        }
        assertArrayEquals(data, store.get(uriBin).getDocumentBinaryData());

        store.delete(uriBin);
        assertNull(store.get(uriBin));

        store.undo(uriBin);                    // undo deletion
        assertArrayEquals(data, store.get(uriBin).getDocumentBinaryData());
    }

    /* ============================================================
     *  5. Delete-all and undo stack interaction
     * ============================================================ */
    @Test
    void deleteAllKeywordAndUndo() throws Exception {
        store.put(text("zoom"), uri1, DocumentFormat.TXT);
        store.put(text("zoom zoom"), uri2, DocumentFormat.TXT);

        Set<URI> gone = store.deleteAll("zoom");
        assertEquals(Set.of(uri1, uri2), gone);
        assertNull(store.get(uri1));
        assertNull(store.get(uri2));

        store.undo();                          // global undo
        assertEquals("zoom", store.get(uri1).getDocumentTxt());
        assertEquals("zoom zoom", store.get(uri2).getDocumentTxt());
    }

    /* ============================================================
     *  6. Stand-alone BTreeImpl put / get / replace
     * ============================================================ */
    @Test
    void btreePutGetAndReplace() throws Exception {
        BTree<URI, Document> tree = new BTreeImpl<>();
        tree.setPersistenceManager(new DocumentPersistenceManager(tempDir));

        URI u = URI.create("http://x/doc");
        Document d1 = new DocumentImpl(u, "one", null);
        Document d2 = new DocumentImpl(u, "two", null);

        assertNull(tree.put(u, d1));                // initial insert
        assertSame(d1, tree.get(u));                // basic get
        assertSame(d1, tree.put(u, d2));            // replace returns old
        assertSame(d2, tree.get(u));                // get returns new
    }

    /* ============================================================
     *  7. moveToDisk + deserialize lifecycle
     * ============================================================ */
    @Test
    void btreeMoveToDiskRoundTrip() throws Exception {
        BTree<URI, Document> tree = new BTreeImpl<>();
        DocumentPersistenceManager pm = new DocumentPersistenceManager(tempDir);
        tree.setPersistenceManager(pm);

        URI u = URI.create("http://disk/doc");
        Document d = new DocumentImpl(u, "persist me", null);

        tree.put(u, d);
        tree.moveToDisk(u);                         // serialize + null-out

        // file should exist
        File json = jsonPath(tempDir, u);
        assertTrue(json.exists());

        Document back = tree.get(u);                // deserialize
        assertEquals("persist me", back.getDocumentTxt());
        assertFalse(json.exists(), "JSON deleted after deserialize");
    }

    /* ============================================================
     *  8. Doc-count eviction respects LRU order
     * ============================================================ */
    @Test
    void evictionByDocCountLruOrder() throws Exception {
        store.setMaxDocumentCount(2);

        // put three docs
        store.put(text("A"), uri1, DocumentFormat.TXT);      // time0
        store.put(text("B"), uri2, DocumentFormat.TXT);      // time1
        store.put(text("C"), uri3, DocumentFormat.TXT);      // time2 -> evicts uri1

        File expectedFile = jsonPath(tempDir, uri1);
        assertTrue(expectedFile.exists(), "Document at uri1 should have been moved to disk");

        // Access uri2 so it's most-recent
        assertEquals("B", store.get(uri2).getDocumentTxt());

        // Put another doc -> should evict uri3 now (LRU)
        URI uri4 = URI.create("http://doc/4");
        store.put(text("D"), uri4, DocumentFormat.TXT);

        //assertNull(store.get(uri3));                         // uri3 evicted
        assertEquals("B", store.get(uri2).getDocumentTxt()); // still resident
    }

    /* ============================================================
     *  9. Byte-limit eviction + physical JSON file presence
     * ============================================================ */
    @Test
    void evictionByByteLimitCreatesAndDeletesFile() throws Exception {
        // each doc ~4 bytes
        store.setMaxDocumentBytes(8);    // ≈ two docs

        store.put(text("one"),   uri1, DocumentFormat.TXT); // +3
        store.put(text("two"),   uri2, DocumentFormat.TXT); // +3  total 6
        store.put(text("three"), uri3, DocumentFormat.TXT); // +5 → exceeds 8, evicts LRU (uri1)

        File jsonFile = jsonPath(tempDir, uri1);
        assertTrue(jsonFile.exists(), "Evicted doc JSON should exist");

        // bring it back
        assertEquals("one", store.get(uri1).getDocumentTxt());
        assertFalse(jsonFile.exists(), "File deleted after deserialize");
    }

    /* ============================================================
     *  10. Eviction order after lowering maxDocumentCount
     * ============================================================ */
    @Test
    void countLimitEvictionAndRehydrate() throws Exception {
        // --------- 0. helper URIs & texts ---------
        URI u1 = URI.create("http://docs/1");
        URI u2 = URI.create("http://docs/2");
        URI u3 = URI.create("http://docs/3");
        URI u4 = URI.create("http://docs/4");
        URI u5 = URI.create("http://docs/5");

        store.put(text("one"),   u1, DocumentFormat.TXT);
        store.put(text("two"),   u2, DocumentFormat.TXT);
        store.put(text("three"), u3, DocumentFormat.TXT);
        store.put(text("four"),  u4, DocumentFormat.TXT);
        store.put(text("five"),  u5, DocumentFormat.TXT);

        // --------- 1. lower limit to 3 → evict LRU (u1, u2) ---------
        store.setMaxDocumentCount(3);

        File u1File = jsonPath(tempDir, u1);
        File u2File = jsonPath(tempDir, u2);

        assertTrue(u1File.exists(), "u1 should be on disk");
        assertTrue(u2File.exists(), "u2 should be on disk");

        // --------- 2. Access u1 (on disk) → reload to RAM ---------
        assertEquals("one", store.get(u1).getDocumentTxt());

        // u1 JSON should be deleted after deserialize
        assertFalse(u1File.exists(), "u1 JSON should be deleted after lazy load");

        // To maintain the 3-doc limit, the *current* LRU in RAM is u3, so it gets moved out
        File u3File = jsonPath(tempDir, u3);
        assertTrue(u3File.exists(), "u3 should now be evicted to disk");

        // --------- 3. Spot-check: u2 still on disk, u4/u5 still in RAM ---------
        assertTrue(u2File.exists(), "u2 should still reside on disk");
        assertEquals("four", store.get(u4).getDocumentTxt()); // still quick hit
        assertEquals("five", store.get(u5).getDocumentTxt()); // still quick hit
    }

    /* ============================================================
     *  11. Ten-document scenario, limit 5, LRU shuffle
     * ============================================================ */
    @Test
    void tenDocsLimitFiveEvictionAndRehydrate() throws Exception {
        // ---------- create 10 docs ----------
        URI[] uris = new URI[10];
        for (int i = 0; i < 10; i++) {
            uris[i] = URI.create("http://doc/" + (i + 1));              // http://doc/1 .. /10
            store.put(text("doc" + (i + 1)), uris[i], DocumentFormat.TXT);
        }

        // ---------- lower limit to 5; oldest 5 (index 0-4) should be evicted ----------
        store.setMaxDocumentCount(5);

        for (int i = 0; i < 5; i++) {
            File f = jsonPath(tempDir, uris[i]);
            assertTrue(f.exists(), "uri" + (i + 1) + " should be on disk");
        }
        for (int i = 5; i < 10; i++) {
            assertEquals("doc" + (i + 1), store.get(uris[i]).getDocumentTxt());
        }

        // ---------- bring uri3 (index 2) back from disk ----------
        assertEquals("doc3", store.get(uris[2]).getDocumentTxt());

        // its JSON should be gone now
        assertFalse(jsonPath(tempDir, uris[2]).exists(), "uri3 JSON should be deleted after deserialize");

        // -------- memory must still be 5 => uri6 (index 5) is now LRU and must be evicted ----------
        File uri6File = jsonPath(tempDir, uris[5]);
        assertTrue(uri6File.exists(), "uri6 should now be the evicted document");

        // quick sanity: uri1/2/4/5 remain on disk
        for (int idx : new int[]{0,1,3,4}) {
            assertTrue(jsonPath(tempDir, uris[idx]).exists(), "uri" + (idx+1) + " should remain on disk");
        }
    }


    /* ---------- helper replicating DocumentPersistenceManager's naming ---------- */
    private static File jsonPath(File baseDir, URI uri) {
        String host = uri.getHost();
        String path = uri.getPath().startsWith("/") ? uri.getPath().substring(1) : uri.getPath();
        File f = new File(baseDir, host);
        String[] parts = path.split("/");
        for (int i = 0; i < parts.length - 1; i++) f = new File(f, parts[i]);
        return new File(f, parts[parts.length - 1] + ".json");
    }


}
