package studio.hvoya.selftest;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** selftest.txt: первая строка OK или FAIL, дальше по строке на проверку. Пишется после каждой проверки. */
final class Report {
    private final Path file;
    private final List<String> lines = new ArrayList<>();
    private boolean failed;
    private boolean done;
    /** Чем тест занят: попадает в сообщение о превышении времени. */
    volatile String step = "запуск";

    Report(Path file) {
        this.file = file;
    }

    synchronized void check(boolean ok, String what) {
        if (!ok) failed = true;
        line((ok ? "OK   " : "FAIL ") + what);
    }

    synchronized void note(String what) {
        line("---- " + what);
    }

    synchronized void error(String what, Throwable e) {
        failed = true;
        StringWriter trace = new StringWriter();
        e.printStackTrace(new PrintWriter(trace));
        line("FAIL " + what + " (на шаге «" + step + "»): " + String.valueOf(e.getMessage()).replace('\n', ' '));
        trace.toString().lines().limit(12).forEach(l -> line("----   " + l.trim()));
    }

    private void line(String text) {
        System.out.println("[SELFTEST] " + text);
        lines.add(text);
        write();
    }

    synchronized void finish() {
        done = true;
        write();
    }

    private void write() {
        // Пока тест не закончен, первой строкой стоит FAIL: оборванный прогон не должен выглядеть успехом.
        String first = done && !failed && lines.stream().anyMatch(l -> l.startsWith("OK")) ? "OK" : "FAIL";
        try {
            Files.writeString(file, first + "\n" + String.join("\n", lines) + "\n", StandardCharsets.UTF_8);
        } catch (IOException e) {
            System.err.println("[SELFTEST] не записать " + file + ": " + e);
        }
    }
}
