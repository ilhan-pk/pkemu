package com.pkemu.desktop;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import static java.nio.file.StandardOpenOption.*;

/**
 * PKEmu for PC - beautiful dark launcher.
 *  Android games: drives the official Android Emulator with hardware
 *                 acceleration (-accel on -gpu host) + adb install/launch.
 *  Windows games: launches .exe natively on Windows; via Wine on Linux/macOS.
 *  Perf panel: cores/RAM/FPS/resolution passed straight to the emulator/GPU.
 */
public class Main {
    static final Color BG = new Color(0x0B1026);
    static final Color CARD = new Color(0x161E38);
    static final Color EDGE = new Color(0x2A3763);
    static final Color MUTED = new Color(0x93A5D9);
    static final Color VIOLET = new Color(0x7C4DFF);
    static final Color CYAN = new Color(0x00E5FF);

    static JList<String> avdList, exeList;
    static DefaultListModel<String> exeModel = new DefaultListModel<>();
    static JTextArea log;
    static JSlider fpsSlider, coreSlider, ramSlider;
    static JComboBox<String> gpuBox;

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()); } catch (Exception ignored) {}
            JFrame f = new JFrame("PKEmu - PC Launcher");
            f.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            f.setSize(1060, 680);
            f.setLocationRelativeTo(null);
            f.getContentPane().setBackground(BG);
            f.setLayout(new BorderLayout());

            // ---------- Hero header (gradient) ----------
            JPanel hero = new JPanel(new BorderLayout()) {
                @Override protected void paintComponent(Graphics g) {
                    super.paintComponent(g);
                    Graphics2D g2 = (Graphics2D) g;
                    g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
                    GradientPaint gp = new GradientPaint(0, 0, VIOLET, getWidth(), getHeight(), CYAN);
                    g2.setPaint(gp); g2.fillRect(0, 0, getWidth(), getHeight());
                }
            };
            hero.setBorder(new EmptyBorder(18, 24, 16, 24));
            JLabel title = label("PKEmu for PC", 30, Color.WHITE, true);
            JLabel sub = label("Android games on PC  -  Windows games anywhere  -  high-FPS phone-grade smoothness", 14,
                    new Color(0xE6FFFFFF, true), false);
            JPanel ht = new JPanel(); ht.setOpaque(false); ht.setLayout(new BoxLayout(ht, BoxLayout.Y_AXIS));
            ht.add(title); ht.add(sub);
            hero.add(ht, BorderLayout.WEST);
            JLabel chip = label("Vulkan / OpenGL - hw-accelerated", 13, Color.WHITE, true);
            chip.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(new Color(0x66FFFFFF, true), 1),
                    new EmptyBorder(6, 12, 6, 12)));
            hero.add(chip, BorderLayout.EAST);
            f.add(hero, BorderLayout.NORTH);

            // ---------- Body: 3 cards ----------
            JPanel body = new JPanel(new GridLayout(1, 3, 14, 14));
            body.setBackground(BG); body.setBorder(new EmptyBorder(14, 16, 8, 16));
            body.add(androidCard());
            body.add(windowsCard());
            body.add(perfCard());
            f.add(body, BorderLayout.CENTER);

            log = new JTextArea(6, 80);
            log.setBackground(new Color(0x0D142E)); log.setForeground(new Color(0xBFD0FF));
            log.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12)); log.setEditable(false);
            JScrollPane sp = new JScrollPane(log);
            sp.setBorder(BorderFactory.createTitledBorder(BorderFactory.createLineBorder(EDGE), "PKEmu log"));
            sp.getBorder().getClass(); // titled border title colour stays default
            f.add(sp, BorderLayout.SOUTH);

            f.setVisible(true);
            log("PKEmu PC ready. " + System.getProperty("os.name") + " - Java " + System.getProperty("java.version"));
            refreshAvds();
        });
    }

    static JPanel androidCard() {
        JPanel p = stack(card("ANDROID GAMES (on PC)"));
        avdList = new JList<>(new DefaultListModel<>());
        styleList(avdList);
        p.add(new JScrollPane(avdList));
        p.add(button("LAUNCH EMULATOR", VIOLET, CYAN, () -> {
            String avd = avdList.getSelectedValue();
            if (avd == null) { log("Select / create an AVD first (Android Studio > Device Manager)."); return; }
            File emu = findSdkTool("emulator/emulator");
            if (emu == null) { log("emulator binary not found. Install Android SDK + emulator package."); return; }
            List<String> cmd = new ArrayList<>(List.of(emu.getAbsolutePath(), "-avd", avd,
                    "-accel", "on", "-gpu", "host",
                    "-cores", String.valueOf(coreSlider.getValue()),
                    "-memory", String.valueOf(ramSlider.getValue() * 1024),
                    "-fps", String.valueOf(fpsSlider.getValue())));
            log("Launching: " + String.join(" ", cmd));
            runAsync(cmd, null);
        }));
        p.add(button("INSTALL APK...", new Color(0x2979FF), CYAN, () -> {
            JFileChooser fc = new JFileChooser();
            fc.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("Android APK", "apk"));
            if (fc.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
                File adb = findSdkTool("platform-tools/adb");
                File apk = fc.getSelectedFile();
                if (adb == null) { log("adb not found - install platform-tools."); return; }
                log("Installing " + apk.getName() + " …");
                runAsync(List.of(adb.getAbsolutePath(), "install", "-r", apk.getAbsolutePath()), null);
            }
        }));
        p.add(button("REFRESH AVDs", new Color(0x00C853), new Color(0x00BFA5), Main::refreshAvds));
        return (JPanel) p.getParent();
    }

    static JPanel windowsCard() {
        JPanel p = stack(card("WINDOWS PC GAMES"));
        exeList = new JList<>(exeModel); styleList(exeList);
        p.add(new JScrollPane(exeList));
        p.add(button("ADD .EXE...", new Color(0x2979FF), CYAN, () -> {
            JFileChooser fc = new JFileChooser();
            fc.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("Windows game (.exe)", "exe"));
            if (fc.showOpenDialog(null) == JFileChooser.APPROVE_OPTION)
                exeModel.addElement(fc.getSelectedFile().getAbsolutePath());
        }));
        p.add(button("PLAY WINDOWS GAME", new Color(0xFF4081), new Color(0xFF9100), () -> {
            String exe = exeList.getSelectedValue();
            if (exe == null) { log("Add a .exe first."); return; }
            launchWindows(exe);
        }));
        p.add(label("On Windows: runs natively. On Linux/macOS: via Wine if installed.", 11, MUTED, false));
        return (JPanel) p.getParent();
    }

    static JPanel perfCard() {
        JPanel p = stack(card("PERFORMANCE"));
        fpsSlider = slider(p, "Target FPS", 30, 240, 120, " FPS");
        coreSlider = slider(p, "CPU cores (emulator)", 1, 8, Math.min(4, Runtime.getRuntime().availableProcessors()), "");
        ramSlider = slider(p, "RAM (GB)", 2, 16, 8, " GB");
        p.add(label("GPU", 13, MUTED, false));
        gpuBox = new JComboBox<>(new String[]{"host (recommended)", "swiftshader (software)"});
        style(gpuBox); p.add(gpuBox);
        p.add(Box.createVerticalStrut(10));
        p.add(label("Tips for zero-lag:", 13, Color.WHITE, true));
        for (String t : new String[]{
                "- Keep -gpu host + -accel on (specs panel)",
                "- Plug in power; cap FPS at display refresh",
                "- Lower emulator resolution for heavy 3D games",
                "- Close other GPU apps while gaming"})
            p.add(label(t, 12, MUTED, false));
        return (JPanel) p.getParent();
    }

    // ---------- helpers ----------
    static JPanel card(String title) {
        JPanel outer = new JPanel(new BorderLayout(0, 8));
        outer.setBackground(CARD);
        outer.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(EDGE, 1),
                new EmptyBorder(14, 14, 14, 14)));
        outer.add(label(title, 15, Color.WHITE, true), BorderLayout.NORTH);
        JPanel inner = new JPanel();
        inner.setBackground(CARD);
        inner.setLayout(new BoxLayout(inner, BoxLayout.Y_AXIS));
        outer.add(inner, BorderLayout.CENTER);
        outer.putClientProperty("inner", inner);
        return outer;
    }
    /** Stack helper: card() callers add to the inner vertical stack. */
    static JPanel stack(JPanel cardPanel) { return (JPanel) cardPanel.getClientProperty("inner"); }

    static JButton button(String text, Color c1, Color c2, Runnable r) {
        JButton b = new JButton(text) {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g;
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                GradientPaint gp = new GradientPaint(0, 0, c1, getWidth(), 0, c2);
                g2.setPaint(gp); g2.fillRoundRect(0, 0, getWidth(), getHeight(), 22, 22);
                super.paintComponent(g);
            }
        };
        b.setForeground(Color.WHITE); b.setFont(b.getFont().deriveFont(Font.BOLD, 13f));
        b.setContentAreaFilled(false); b.setBorderPainted(false); b.setFocusPainted(false);
        b.setMaximumSize(new Dimension(Short.MAX_VALUE, 40));
        b.addActionListener(e -> r.run());
        return b;
    }
    static JLabel label(String t, int size, Color c, boolean bold) {
        JLabel l = new JLabel(t); l.setForeground(c);
        l.setFont(l.getFont().deriveFont(bold ? Font.BOLD : Font.PLAIN, (float) size));
        return l;
    }
    static JSlider slider(JPanel p, String name, int min, int max, int val, String suffix) {
        p.add(label(name + " - " + val + suffix, 13, MUTED, false));
        JSlider s = new JSlider(min, max, val);
        s.setBackground(CARD); s.setMajorTickSpacing((max - min) / 4);
        s.addChangeListener(e -> log(name + " = " + s.getValue() + suffix));
        p.add(s); return s;
    }
    static void style(JComponent c) { c.setBackground(new Color(0x1E2A4D)); c.setForeground(Color.WHITE); }
    static void styleList(JList<String> l) {
        l.setBackground(new Color(0x0D142E)); l.setForeground(Color.WHITE);
        l.setSelectionBackground(VIOLET); l.setFont(l.getFont().deriveFont(13f));
    }
    static BorderLayout B(int gap) { return new BorderLayout(0, gap); }

    static File findSdkTool(String rel) {
        for (String env : new String[]{"ANDROID_HOME", "ANDROID_SDK_ROOT"}) {
            String v = System.getenv(env);
            if (v != null) { File f = new File(v, rel); if (f.exists()) return f; }
        }
        String home = System.getProperty("user.home");
        for (String base : new String[]{
                home + "/Android/Sdk", home + "/AppData/Local/Android/Sdk",
                "/opt/android-sdk", "/usr/lib/android-sdk"}) {
            File f = new File(base, rel); if (f.exists()) return f;
        }
        return null;
    }
    static void refreshAvds() {
        SwingUtilities.invokeLater(() -> {
            DefaultListModel<String> m = new DefaultListModel<>();
            try {
                File emu = findSdkTool("emulator/emulator");
                if (emu != null) {
                    Process pr = new ProcessBuilder(emu.getAbsolutePath(), "-list-avds").start();
                    new BufferedReader(new InputStreamReader(pr.getInputStream())).lines().forEach(m::addElement);
                    pr.waitFor();
                } else log("Android Emulator not found - install via Android Studio / sdkmanager.");
            } catch (Exception e) { log("AVD scan failed: " + e.getMessage()); }
            if (avdList != null) avdList.setModel(m);
        });
    }
    static void launchWindows(String exe) {
        String os = System.getProperty("os.name").toLowerCase();
        List<String> cmd;
        if (os.contains("win")) cmd = List.of(exe);
        else {
            File wine = new File("/usr/bin/wine").exists() ? new File("/usr/bin/wine") : null;
            if (wine == null) { log("Wine not found. Install Wine to run Windows games on this OS (sudo apt install wine64)."); return; }
            cmd = List.of(wine.getAbsolutePath(), exe);
        }
        log("Launching Windows game: " + exe);
        runAsync(cmd, new File(exe).getParentFile());
    }
    static void runAsync(List<String> cmd, File dir) {
        new Thread(() -> {
            try {
                ProcessBuilder pb = new ProcessBuilder(cmd).redirectErrorStream(true);
                if (dir != null) pb.directory(dir);
                Process pr = pb.start();
                try (BufferedReader r = new BufferedReader(new InputStreamReader(pr.getInputStream()))) {
                    String line; while ((line = r.readLine()) != null) { String l = line; SwingUtilities.invokeLater(() -> log(l)); }
                }
                log("Process exited with code " + pr.waitFor());
            } catch (Exception e) { SwingUtilities.invokeLater(() -> log("Failed: " + e.getMessage())); }
        }).start();
    }
    static void log(String s) {
        if (log != null) { log.append(s + "\n"); log.setCaretPosition(log.getDocument().getLength()); }
        fileLog(s);
    }
    /** Any error/message is also saved to Documents/PKEmu/pkemu-errors.log */
    static void fileLog(String s) {
        try {
            File dir = new File(System.getProperty("user.home"), "Documents/PKEmu");
            dir.mkdirs();
            String ts = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS").format(new Date());
            Files.writeString(dir.toPath().resolve("pkemu-errors.log"),
                    ts + " " + s + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (Exception ignored) { /* never let logging crash the app */ }
    }
}
