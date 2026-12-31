package com.mycar.home;
import java.util.*;

/** Turns an ELM327 reply to mode 03 into fault codes such as P0301. */
final class Codes {
    static String read(String reply, boolean can) {
        List<String> found = new ArrayList<>();
        boolean answered = false;
        StringBuilder joined = new StringBuilder();
        for (String line : reply.split("[\r\n]+")) {
            String hex = line.replace(" ", "").replaceFirst("^[0-9A-F]:", "");
            if (!hex.matches("[0-9A-F]+") || hex.length() < 4) continue;
            if (can) {
                joined.append(hex);
            } else if (hex.startsWith("43")) {
                answered = true;
                for (int i = 2; i + 4 <= hex.length(); i += 4) add(found, hex.substring(i, i + 4));
            }
        }
        if (can) {
            // Each CAN reply is "43", a count, then the codes.
            int at = joined.indexOf("43");
            while (at >= 0 && at + 4 <= joined.length()) {
                answered = true;
                int count = Integer.parseInt(joined.substring(at + 2, at + 4), 16);
                int i = at + 4;
                for (int n = 0; n < count && i + 4 <= joined.length(); n++, i += 4) add(found, joined.substring(i, i + 4));
                at = joined.indexOf("43", i);
            }
        }
        if (!found.isEmpty()) return "Fault codes: " + String.join(", ", found);
        return answered || reply.contains("NO DATA") ? "No stored fault codes." : "Could not read codes: " + reply;
    }

    private static void add(List<String> found, String hex) {
        if (hex.equals("0000")) return;
        int first = Integer.parseInt(hex.substring(0, 1), 16);
        found.add("" + "PCBU".charAt(first >> 2) + (first & 3) + hex.substring(1));
    }
}
