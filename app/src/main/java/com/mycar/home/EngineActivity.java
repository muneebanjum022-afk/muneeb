package com.mycar.home;
import android.Manifest;
import android.app.*;
import android.bluetooth.*;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.*;
import android.view.WindowManager;
import android.widget.*;
import java.io.*;
import java.util.*;

/** Live readings from a paired ELM327 Bluetooth OBD-II adapter. */
public class EngineActivity extends Activity {
    private static final UUID SPP = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");
    private static final String[] LABELS = {"RPM", "Speed km/h", "Coolant °C", "Throttle %", "Engine load %", "Intake air °C", "Intake kPa", "Battery"};
    private static final String[] PIDS = {"010C", "010D", "0105", "0111", "0104", "010F", "010B", "ATRV"};
    private final TextView[] values = new TextView[LABELS.length];
    private TextView status;
    private volatile boolean running;
    private volatile BluetoothSocket socket;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LinearLayout root = Ui.box(this, LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);
        LinearLayout top = Ui.box(this, LinearLayout.HORIZONTAL);
        top.addView(Ui.button(this, "Back", this::finish), Ui.lp(this, -2, -2, 0));
        status = Ui.text(this, "Not connected", 15, Ui.GREY);
        top.addView(status, Ui.lp(this, 0, -2, 1));
        top.addView(Ui.button(this, "Choose adapter", this::choose), Ui.lp(this, -2, -2, 0));
        root.addView(top);
        LinearLayout row = null;
        for (int i = 0; i < LABELS.length; i++) {
            if (i % 4 == 0) {
                row = Ui.box(this, LinearLayout.HORIZONTAL);
                root.addView(row, new LinearLayout.LayoutParams(-1, 0, 1));
            }
            LinearLayout card = Ui.box(this, LinearLayout.VERTICAL);
            card.setGravity(android.view.Gravity.CENTER);
            card.setBackground(Ui.round(this, Ui.CARD));
            values[i] = Ui.text(this, "--", 40, Color.WHITE);
            card.addView(values[i]);
            card.addView(Ui.text(this, LABELS[i], 14, Ui.RED));
            row.addView(card, Ui.lp(this, 0, -1, 1));
        }
        setContentView(root);
    }

    private void choose() {
        if (Build.VERSION.SDK_INT >= 31 && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT}, 1);
            return;
        }
        BluetoothAdapter bt = BluetoothAdapter.getDefaultAdapter();
        if (bt == null || !bt.isEnabled()) { status.setText("Turn Bluetooth on first"); return; }
        List<BluetoothDevice> list = new ArrayList<>(bt.getBondedDevices());
        if (list.isEmpty()) { status.setText("Pair the OBD adapter in Android Bluetooth settings first"); return; }
        String[] names = new String[list.size()];
        for (int i = 0; i < names.length; i++) names[i] = list.get(i).getName() + "  " + list.get(i).getAddress();
        new AlertDialog.Builder(this).setItems(names, (d, i) -> connect(list.get(i))).show();
    }

    private void connect(BluetoothDevice device) {
        stop();
        running = true;
        status.setText("Connecting...");
        new Thread(() -> {
            try (BluetoothSocket s = device.createRfcommSocketToServiceRecord(SPP)) {
                socket = s;
                s.connect();
                InputStream in = s.getInputStream();
                OutputStream out = s.getOutputStream();
                for (String cmd : new String[]{"ATZ", "ATE0", "ATL0", "ATS0", "ATSP0"}) send(in, out, cmd);
                show(status, "Live from your car");
                while (running && socket == s) {
                    for (int i = 0; i < PIDS.length && running; i++) show(values[i], decode(PIDS[i], send(in, out, PIDS[i])));
                }
            } catch (IOException e) {
                if (running) show(status, "Connection lost. Is the ignition on?");
            }
        }).start();
    }

    private String send(InputStream in, OutputStream out, String cmd) throws IOException {
        out.write((cmd + "\r").getBytes("US-ASCII"));
        out.flush();
        StringBuilder r = new StringBuilder();
        for (int c; (c = in.read()) != '>'; ) {
            if (c < 0) throw new IOException("closed");
            r.append((char) c);
        }
        return r.toString().trim();
    }

    static String decode(String pid, String reply) {
        if (pid.equals("ATRV")) return reply;
        String hex = reply.replaceAll("[\\s]", "");
        int at = hex.indexOf("41" + pid.substring(2));
        if (at < 0) return "--";
        try {
            int a = Integer.parseInt(hex.substring(at + 4, at + 6), 16);
            switch (pid) {
                case "010C": return String.valueOf((a * 256 + Integer.parseInt(hex.substring(at + 6, at + 8), 16)) / 4);
                case "0105": case "010F": return String.valueOf(a - 40);
                case "0111": case "0104": return String.valueOf(a * 100 / 255);
                default: return String.valueOf(a);
            }
        } catch (RuntimeException e) {
            return "--";
        }
    }

    private void show(TextView t, String s) { runOnUiThread(() -> t.setText(s)); }

    private void stop() {
        running = false;
        try { if (socket != null) socket.close(); } catch (IOException ignored) {}
    }

    @Override protected void onDestroy() { stop(); super.onDestroy(); }
}
