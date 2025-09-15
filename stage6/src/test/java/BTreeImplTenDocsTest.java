import edu.yu.cs.com1320.project.impl.BTreeImpl;
import edu.yu.cs.com1320.project.stage6.Document;
import edu.yu.cs.com1320.project.stage6.impl.DocumentImpl;
import edu.yu.cs.com1320.project.stage6.impl.DocumentPersistenceManager;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.net.URI;
import java.util.HashMap;

import static org.junit.jupiter.api.Assertions.*;

public class BTreeImplTenDocsTest {

    private BTreeImpl<URI, Document> btree;

    @BeforeEach
    public void init() {
        btree = new BTreeImpl<>();
        btree.setPersistenceManager(new DocumentPersistenceManager(new File(System.getProperty("user.dir"))));
    }

    @Test
    public void testPutAndGetTenDocuments() throws Exception {
        for (int i = 0; i < 10; i++) {
            URI uri = new URI("http://doc" + i + ".com");
            String text = "Document content number " + i;
            Document doc = new DocumentImpl(uri, text, createWordMap(text));
            btree.put(uri, doc);
        }

        // Verify all 10 are retrievable
        for (int i = 0; i < 10; i++) {
            URI uri = new URI("http://doc" + i + ".com");
            Document retrieved = btree.get(uri);
            assertNotNull(retrieved);
            assertEquals("Document content number " + i, retrieved.getDocumentTxt());
        }
    }

    private HashMap<String, Integer> createWordMap(String text) {
        HashMap<String, Integer> map = new HashMap<>();
        for (String word : text.split("\\s+")) {
            map.put(word, map.getOrDefault(word, 0) + 1);
        }
        return map;
    }
}
