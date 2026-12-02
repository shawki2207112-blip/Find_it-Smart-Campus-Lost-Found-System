package com.findit.match;

import java.util.HashSet;
import java.util.Set;

/** Splits text into lowercase keyword tokens with common stopwords removed. */
public final class TextTokenizer {

    private static final Set<String> STOPWORDS = Set.of(
            "a", "an", "the", "and", "or", "of", "in", "on", "at", "to", "for", "with", "is", "it", "my", "was",
            "has", "have", "had", "this", "that", "near", "by", "from", "as", "are", "be", "i", "me", "found",
            "lost", "left", "his", "her", "their", "its", "very", "some");

    private TextTokenizer() {
    }

    public static Set<String> tokens(String text) {
        Set<String> result = new HashSet<>();
        if (text == null) {
            return result;
        }
        for (String token : text.toLowerCase().split("[^a-z0-9]+")) {
            if (token.length() > 1 && !STOPWORDS.contains(token)) {
                result.add(token);
            }
        }
        return result;
    }

    /** Jaccard similarity |A and B| / |A or B|; 0 when either set is empty. */
    public static double jaccard(Set<String> a, Set<String> b) {
        if (a.isEmpty() || b.isEmpty()) {
            return 0.0;
        }
        Set<String> intersection = new HashSet<>(a);
        intersection.retainAll(b);
        Set<String> union = new HashSet<>(a);
        union.addAll(b);
        return (double) intersection.size() / union.size();
    }
}
