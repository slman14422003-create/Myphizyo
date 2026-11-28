package com.ast2012a.clinicalmaster;

import java.io.File;
import java.util.Locale;

final class LocalFile {
    final String name;
    final long size;
    final long modified;

    LocalFile(File f) {
        this.name = f.getName();
        this.size = f.length();
        this.modified = f.lastModified();
    }

    String extension() {
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot == name.length() - 1) return "";
        return name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }
}
