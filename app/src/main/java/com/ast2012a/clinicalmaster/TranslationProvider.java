package com.ast2012a.clinicalmaster;

import android.content.Context;

import java.util.List;

interface TranslationProvider {
    interface Control {
        boolean cancelled();
    }

    final class Out {
        final String text;
        final String source;

        Out(String text, String source) {
            this.text = text;
            this.source = source;
        }
    }

    final class Failure extends Exception {
        final int code;

        Failure(int code) {
            super("translation failure " + code);
            this.code = code;
        }

        Failure(int code, Throwable cause) {
            super("translation failure " + code, cause);
            this.code = code;
        }
    }

    final class Alt {
        final String pos;
        final List<String> terms;

        Alt(String pos, List<String> terms) {
            this.pos = pos;
            this.terms = terms;
        }
    }

    final class Dict {
        final String main;
        final String source;
        final List<Alt> alternatives;
        final List<String> definitions;

        Dict(String main, String source, List<Alt> alternatives, List<String> definitions) {
            this.main = main;
            this.source = source;
            this.alternatives = alternatives;
            this.definitions = definitions;
        }
    }

    String id();

    boolean online();

    boolean usable(Context context, String source, String target);

    Out translate(String text, String source, String target, Control control) throws Failure;

    void abort();
}
