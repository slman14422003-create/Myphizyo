package com.ast2012a.clinicalmaster;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SearchNormTest {
    @Test
    public void foldsArabicVariantsAndDiacritics() {
        assertEquals(SearchNorm.norm("\u0625\u0646\u0632\u0644\u0627\u0642"), SearchNorm.norm("\u0627\u0646\u0632\u0644\u0627\u0642"));
        assertEquals(SearchNorm.norm("\u0645\u062F\u0631\u0633\u0629"), SearchNorm.norm("\u0645\u062F\u0631\u0633\u0647"));
        assertEquals(SearchNorm.norm("\u0639\u0644\u0649"), SearchNorm.norm("\u0639\u0644\u064A"));
        assertEquals(SearchNorm.norm("\u0643\u064E\u062A\u064E\u0628\u064E"), SearchNorm.norm("\u0643\u062A\u0628"));
    }

    @Test
    public void toleratesTyposButNotShortWords() {
        assertTrue(SearchNorm.near("dsic", "disc"));
        assertTrue(SearchNorm.near("osteoarthritus", "osteoarthritis"));
        assertFalse(SearchNorm.near("abc", "abd"));
        assertFalse(SearchNorm.near("knee", "knit"));
    }
}
