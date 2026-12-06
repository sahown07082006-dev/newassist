package dev.minimalide.compat.jdt;

import java.util.Objects;

public final class RuntimeVersion implements Comparable<RuntimeVersion> {

    private final int[] vnum;
    private final String raw;

    private RuntimeVersion(int[] vnum, String raw) {
        this.vnum = vnum;
        this.raw = raw;
    }

    public static RuntimeVersion parse(String version) {
        Objects.requireNonNull(version, "version string");
        int cut = version.length();
        for (int i = 0; i < version.length(); i++) {
            char c = version.charAt(i);
            if (c == '-' || c == '+') {
                cut = i;
                break;
            }
        }
        String vstr = version.substring(0, cut);
        if (vstr.isEmpty()) throw invalid(version);
        String[] parts = vstr.split("\\.", -1);
        int[] v = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            String p = parts[i];
            if (p.isEmpty()) throw invalid(version);
            int value;
            try {
                value = Integer.parseInt(p);
            } catch (NumberFormatException e) {
                throw invalid(version);
            }
            if (value < 0) throw invalid(version);
            v[i] = value;
        }
        return new RuntimeVersion(v, version);
    }

    @Override
    public int compareTo(RuntimeVersion other) {
        int n = Math.max(this.vnum.length, other.vnum.length);
        for (int i = 0; i < n; i++) {
            int a = i < this.vnum.length ? this.vnum[i] : 0;
            int b = i < other.vnum.length ? other.vnum[i] : 0;
            if (a != b) return a < b ? -1 : 1;
        }
        return 0;
    }

    @Override
    public String toString() {
        return raw;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof RuntimeVersion && compareTo((RuntimeVersion) o) == 0;
    }

    @Override
    public int hashCode() {
        int h = 0;
        for (int x : vnum) h = h * 31 + x;
        return h;
    }

    private static IllegalArgumentException invalid(String version) {
        return new IllegalArgumentException("Invalid version string: '" + version + "'");
    }
}