package com.ast2012a.clinicalmaster;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class LocalFileStoreTest {
    @Test
    public void sanitizeReplacesIllegalCharacters() {
        assertEquals("a_b_c.pdf", LocalFileStore.sanitize("a/b:c.pdf"));
    }

    @Test
    public void sanitizeStripsLeadingDots() {
        assertEquals("hidden.pdf", LocalFileStore.sanitize("..hidden.pdf"));
    }

    @Test
    public void sanitizeNeverReturnsEmpty() {
        assertEquals("file", LocalFileStore.sanitize("   "));
        assertEquals("file", LocalFileStore.sanitize(null));
    }

    @Test
    public void sanitizeKeepsExtensionWhenTruncating() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 300; i++) sb.append('x');
        String out = LocalFileStore.sanitize(sb + ".pdf");
        assertTrue(out.endsWith(".pdf"));
        assertFalse(out.length() > 120);
    }
}
