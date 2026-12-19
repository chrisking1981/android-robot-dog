package nl.robot.d435shot;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.hardware.usb.*;
import android.os.*;
import android.util.Log;
import android.widget.*;
import java.io.*;
import java.nio.*;
import java.util.*;
public class Shot extends Activity {
  TextView text;
  ImageView image;
  UsbManager mgr;
  UsbDevice dev;
  boolean busy;
  String action = "chain";
  volatile boolean cancelled;
  void msg(String s) {
    Log.i("D435Shot", s);
    runOnUiThread(() -> text.setText("Robot bench  /  USB\n\n" + s));
  }
  void button(LinearLayout v, String name, String command) {
    Button b = new Button(this);
    b.setText(name);
    b.setOnClickListener(o -> {
      if (!busy) {
        action = command;
        start();
      }
    });
    v.addView(b);
  }
  public void onCreate(Bundle b) {
    super.onCreate(b);
    getWindow().addFlags(128);
    LinearLayout v = new LinearLayout(this);
    v.setOrientation(1);
    v.setPadding(42, 120, 42, 30);
    text = new TextView(this);
    text.setTextSize(18);
    v.addView(text);
    button(v, "Test IDs 1–3 + D435", "chain");
    button(v, "Test IDs 1–3 only", "solo");
    button(v, "D435 single RGB photo", "photo");
    button(v, "D435 stream profiles", "bench");
    button(v, "D435 simultaneous streams", "combo");
    Button stop = new Button(this);
    stop.setText("Stop after current stage");
    stop.setOnClickListener(o -> cancelled = true);
    v.addView(stop);
    image = new ImageView(this);
    v.addView(image);
    ScrollView scroll = new ScrollView(this);
    scroll.addView(v);
    setContentView(scroll);
    mgr = getSystemService(UsbManager.class);
    msg("Read-only servo test. Connect a 1 Mbit/s CDC adapter and three uniquely addressed "
        + "servos.\nNo motion commands.");
    // A one-shot local debug token can only be created in this app's private directory.
    File arm = new File(getFilesDir(), "motion20");
    if (arm.exists()) {
      long age = System.currentTimeMillis() - arm.lastModified();
      if (arm.delete() && age >= 0 && age < 15000) {
        action = "motion";
        stop.setText("Stop motion");
        busy = true;
        msg("Motion requested • clear the shafts. Keep the motor cutoff accessible.");
        text.postDelayed(() -> {
          if (cancelled || !foreground || isDestroyed()) {
            busy = false;
            action = "solo";
            msg("Motion cancelled.");
            return;
          }
          preparePorts();
        }, 900);
      }
      return;
    }
    File token = new File(getFilesDir(), "run-benchmark");
    if (token.delete())
      start();
  }
  @Override
  protected void onDestroy() {
    cancelled = true;
    super.onDestroy();
  }
  volatile boolean foreground;
  @Override
  protected void onResume() {
    super.onResume();
    foreground = true;
  }
  @Override
  protected void onPause() {
    foreground = false;
    super.onPause();
  }
  void start() {
    if (busy)
      return;
    cancelled = false;
    if (action.equals("solo") || action.equals("motion")) {
      busy = true;
      preparePorts();
      return;
    }
    dev = null;
    for (UsbDevice d : mgr.getDeviceList().values())
      if (d.getVendorId() == 32902 && d.getProductId() == 2823)
        dev = d;
    if (dev == null) {
      msg("No D435 with USB ID 8086:0b07 found.");
      return;
    }
    if (checkSelfPermission("android.permission.CAMERA") != 0) {
      msg("Allow camera access to use the D435.");
      requestPermissions(new String[] {"android.permission.CAMERA"}, 1);
      return;
    }
    busy = true;
    if (!mgr.hasPermission(dev))
      mgr.requestPermission(dev,
          PendingIntent.getBroadcast(this, 1,
              new Intent("nl.robot.d435shot.USB").setPackage(getPackageName()),
              PendingIntent.FLAG_IMMUTABLE));
    waitusb(900);
  }
  public void onRequestPermissionsResult(int n, String[] p, int[] r) {
    if (r.length > 0 && r[0] == 0)
      start();
    else
      msg("Camera permission required.");
  }
  void waitusb(int count) {
    if (isFinishing() || isDestroyed() || cancelled) {
      busy = false;
      return;
    }
    if (mgr.hasPermission(dev)) {
      if (action.equals("chain")) {
        preparePorts();
        return;
      }
      new Thread(() -> {
        try {
          if (action.equals("combo"))
            combo();
          else if (action.equals("bench"))
            runBench();
          else
            capture();
        } catch (Exception ex) {
          msg(ex.toString());
        } finally {
          runOnUiThread(() -> busy = false);
        }
      }).start();
    } else if (count > 0)
      text.postDelayed(() -> waitusb(count - 1), 250);
    else {
      busy = false;
      msg("USB permission required.");
    }
  }
  ArrayList<UsbDevice> ports = new ArrayList<>();
  void preparePorts() {
    ports.clear();
    for (UsbDevice a : mgr.getDeviceList().values()) {
      log("USB " + a.getDeviceName() + " " + a.getVendorId() + ":" + a.getProductId() + " "
          + a.getProductName());
      if (a.getVendorId() == 6790 && a.getProductId() == 21971 && a.getInterfaceCount() >= 2
          && a.getInterface(1).getInterfaceClass() == 10)
        ports.add(a);
    }
    ask(0, 0);
  }
  static void log(String s) {
    Log.i("RoboRead", s);
  }
  void ask(int i, int ticks) {
    if (isDestroyed() || isFinishing() || cancelled) {
      busy = false;
      return;
    }
    if (i >= ports.size()) {
      new Thread(() -> {
        try {
          if (action.equals("motion")) {
            try {
              moveChain();
            } finally {
              action = "solo";
            }
          } else
            checkAll();
        } catch (Exception err) {
          log("ERROR " + err);
          msg(err.toString());
        } finally {
          runOnUiThread(() -> busy = false);
        }
      }).start();
      return;
    }
    UsbDevice a = ports.get(i);
    if (mgr.hasPermission(a)) {
      ask(i + 1, 0);
      return;
    }
    if (action.equals("motion")) {
      action = "solo";
      busy = false;
      msg("Grant USB access with the read-only test first. Motion cancelled.");
      return;
    }
    if (ticks == 0) {
      msg("USB access required for " + a.getProductName() + "  " + a.getDeviceName());
      mgr.requestPermission(a,
          PendingIntent.getBroadcast(this, 21 + i,
              new Intent("nl.robot.d435shot.PORT" + i).setPackage(getPackageName()),
              PendingIntent.FLAG_IMMUTABLE));
    }
    if (ticks >= 160) {
      log("No permission " + a.getDeviceName());
      ask(i + 1, 0);
    } else
      text.postDelayed(() -> ask(i, ticks + 1), 250);
  }
  static class Port {
    UsbDeviceConnection conn;
    UsbEndpoint in, out;
    String name;
    int id = -1;
    byte[] readBuf = new byte[128];
    int bytes;
    Port(UsbManager mgr, UsbDevice u) {
      name = u.getDeviceName();
      conn = mgr.openDevice(u);
      if (conn == null)
        return;
      UsbInterface ctrl = u.getInterface(0), bus = u.getInterface(1);
      if (!conn.claimInterface(ctrl, true) || !conn.claimInterface(bus, true)) {
        log("claim failed");
        close();
        return;
      }
      for (int j = 0; j < bus.getEndpointCount(); j++) {
        UsbEndpoint ep = bus.getEndpoint(j);
        if (ep.getType() == 2) {
          if (ep.getDirection() == 128)
            in = ep;
          else
            out = ep;
        }
      }
      byte[] setting = {64, 66, 15, 0, 0, 0, 8};
      int a = conn.controlTransfer(33, 32, 0, ctrl.getId(), setting, 7, 500);
      byte[] verify = new byte[7];
      int b = conn.controlTransfer(161, 33, 0, ctrl.getId(), verify, 7, 500);
      log(name + " CDC write " + a + " read " + b + " rate " + q(verify, 0));
      if (a != 7 || b != 7 || q(verify, 0) != 1000000 || in == null || out == null) {
        close();
        return;
      }
    }
    void close() {
      if (conn != null)
        conn.close();
      conn = null;
    }
    byte[] read(int target, int addr, int len, int timeout) {
      byte[] cmd = Bus.read(target, addr, len);
      if (conn.bulkTransfer(out, cmd, cmd.length, 50) != cmd.length)
        return null;
      int n = 0;
      long end = System.nanoTime() + timeout * 1000000L;
      do {
        int got = conn.bulkTransfer(in, readBuf, n, readBuf.length - n, timeout);
        if (got <= 0)
          return null;
        n += got;
        byte[] b = Bus.response(readBuf, n, target, len);
        if (b != null)
          return b;
      } while (n < 64 && System.nanoTime() < end);
      return null;
    }
    boolean positions(boolean sync, int[] pos) {
      Arrays.fill(pos, -1);
      if (!sync) {
        for (int i = 0; i < 3; i++) {
          byte[] b = read(i + 1, 56, 2, 12);
          if (b != null && b[0] == 0)
            pos[i] = w(b, 1);
        }
      } else {
        byte[] cmd = Bus.syncPosition();
        if (conn.bulkTransfer(out, cmd, cmd.length, 40) != cmd.length)
          return false;
        int n = 0;
        long end = System.nanoTime() + 15000000L;
        while (n < 24 && System.nanoTime() < end) {
          int r = conn.bulkTransfer(in, readBuf, n, readBuf.length - n, 12);
          if (r <= 0)
            break;
          n += r;
        }
        for (int j = 0; j < 3; j++) {
          byte[] b = Bus.response(readBuf, n, j + 1, 2);
          if (b != null && b[0] == 0)
            pos[j] = w(b, 1);
        }
      }
      for (int v : pos)
        if (v < 0 || v > 4095)
          return false;
      return true;
    }
  }
  volatile String phase = "start";
  volatile boolean running = false;
  void power() {
    BatteryManager bm = getSystemService(BatteryManager.class);
    try (PrintWriter wr = new PrintWriter(openFileOutput("power.csv", 0))) {
      wr.println("ms,phase,uA,mV,temp10,plug");
      long t = SystemClock.elapsedRealtime();
      while (running && !isDestroyed()) {
        Intent b = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        int val = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
        wr.println((SystemClock.elapsedRealtime() - t) + "," + phase + "," + val + ","
            + b.getIntExtra("voltage", -1) + "," + b.getIntExtra("temperature", -1) + ","
            + b.getIntExtra("plugged", -1));
        wr.flush();
        Thread.sleep(500);
      }
    } catch (Exception e) {
      log("power " + e);
    }
  }
  void status(Port p, PrintWriter wr, String stage) throws IOException {
    for (int i = 1; i <= 3; i++) {
      byte[] b = p.read(i, 56, 15, 50);
      if (b == null)
        b = p.read(i, 56, 15, 50);
      if (b == null || b[0] != 0)
        throw new IOException("Missing or faulty ID " + i);
      wr.println(stage + "," + i + "," + w(b, 1) + "," + w(b, 3) + "," + w(b, 5) + "," + u(b, 7)
          + "," + u(b, 8) + "," + u(b, 11) + "," + w(b, 14) + "," + u(b, 0));
      wr.flush();
    }
  }
  void runRate(Port p, boolean sync, int hz, PrintWriter wr) throws Exception {
    int[] pos = new int[3];
    long start = System.nanoTime(), next = start, period = 1000000000L / hz;
    int ok = 0, bad = 0;
    StringBuilder rows = new StringBuilder();
    int missed = 0;
    while (!cancelled) {
      long now = System.nanoTime();
      if (now < next) {
        java.util.concurrent.locks.LockSupport.parkNanos(next - now);
        continue;
      }
      if (now - start >= 10000000000L)
        break;
      boolean valid = p.positions(sync, pos);
      long done = System.nanoTime();
      if (valid)
        ok++;
      else
        bad++;
      rows.append(phase)
          .append(',')
          .append(hz)
          .append(',')
          .append((now - start) / 1000)
          .append(',')
          .append((done - now) / 1000)
          .append(',')
          .append(pos[0])
          .append(',')
          .append(pos[1])
          .append(',')
          .append(pos[2])
          .append(',')
          .append(valid ? 1 : 0)
          .append('\n');
      next += period;
      while (next < done) {
        next += period;
        missed++;
      }
      if (bad > 25 && ok == 0)
        break;
    }
    wr.print(rows.toString());
    wr.flush();
    log(phase + " good=" + ok + " failed=" + bad + " skipped=" + missed);
  }
  volatile Throwable cameraError;
  void moveChain() throws Exception {
    ArrayList<Port> found = new ArrayList<>();
    try {
      Port chosen = null;
      for (UsbDevice a : ports) {
        if (!mgr.hasPermission(a))
          throw new IOException("Authorize adapters first");
        Port p = new Port(mgr, a);
        if (p.conn == null)
          throw new IOException("Adapter busy");
        found.add(p);
        boolean ok = true;
        for (int i = 1; i <= 3; i++) {
          byte[] response = p.read(i, 5, 1, 40);
          if (response == null || response[0] != 0 || u(response, 1) != i)
            ok = false;
        }
        if (ok) {
          if (chosen != null)
            throw new IOException("Ambiguous chain");
          chosen = p;
        }
      }
      if (chosen == null)
        throw new IOException("No complete chain");
      try (PrintWriter wr = new PrintWriter(openFileOutput("motion.csv", 0))) {
        new Motion(chosen, this, wr).run();
      }
    } finally {
      for (Port p : found) p.close();
    }
  }
  void checkAll() throws Exception {
    List<Port> opened = new ArrayList<>();
    Thread meter = null;
    try (PrintWriter timings = new PrintWriter(openFileOutput("timings.csv", 0));
        PrintWriter stats = new PrintWriter(openFileOutput("status.csv", 0));
        PrintWriter videos = new PrintWriter(openFileOutput("streams.csv", 0))) {
      timings.println("phase,target_hz,start_us,roundtrip_us,id1,id2,id3,valid");
      stats.println(
          "phase,id,position,speed_raw,load_raw,decivolts,temp_C,moving,current_raw,error");
      videos.println("test,type,width,height,target,got_fps,complete,seconds,other_packets,empty_"
          + "packets,p95_ms,max_ms,valid_pct,MB_s,missed_est");
      Port selected = null;
      for (UsbDevice a : ports)
        if (mgr.hasPermission(a)) {
          Port p = new Port(mgr, a);
          if (p.conn == null)
            continue;
          opened.add(p);
          boolean all = true;
          for (int i = 1; i <= 3; i++) {
            byte[] b = p.read(i, 5, 1, 40);
            if (b == null)
              b = p.read(i, 5, 1, 40);
            if (b == null || u(b, 1) != i || b[0] != 0)
              all = false;
          }
          if (all) {
            if (selected != null)
              throw new IOException("Multiple chains with the same IDs");
            selected = p;
          }
        }
      if (selected == null)
        throw new IOException("No complete chain on IDs 1, 2, 3");
      status(selected, stats, "start");
      int[] temp = new int[3];
      boolean supportsSync = false;
      for (int i = 0; i < 3; i++)
        if (selected.positions(true, temp))
          supportsSync = true;
      log("sync=" + supportsSync + " adapters=" + opened.size());
      msg("IDs 1, 2, 3 ready • " + opened.size() + " adapters\nBaseline");
      phase = "idle";
      running = true;
      meter = new Thread(this::power);
      meter.start();
      Thread.sleep(7000);
      int idx = 0;
      for (boolean cam : new boolean[] {false, true}) {
        if (cam && action.equals("solo"))
          break;
        for (boolean sync : new boolean[] {false, true}) {
          if (sync && !supportsSync)
            continue;
          for (int hz : new int[] {50, 100, 250}) {
            if (cancelled)
              return;
            phase = (cam ? "rgbd" : "alone") + "_" + (sync ? "sync" : "serial") + "_" + hz;
            status(selected, stats, phase);
            msg("IDs 1, 2, 3 • " + (sync ? "SyncRead" : "Sequential") + " • " + hz + " Hz\n"
                + (cam ? "RGB + depth at 30 fps" : "Camera idle"));
            Thread camera = null;
            cameraError = null;
            if (cam) {
              final int round = ++idx;
              camera = new Thread(() -> {
                UsbDeviceConnection c = null;
                try {
                  c = mgr.openDevice(dev);
                  if (c == null)
                    throw new IOException("Camera inaccessible");
                  for (int id : new int[] {0, 1, 3, 4})
                    if (!c.claimInterface(dev.getInterface(id), true))
                      throw new IOException("Camera interface busy");
                  measure(c, videos, round, new int[] {30, 30, 11});
                  videos.flush();
                } catch (Exception e) {
                  cameraError = e;
                } finally {
                  if (c != null)
                    c.close();
                }
              });
              camera.start();
              Thread.sleep(2200);
            }
            try {
              runRate(selected, sync, hz, timings);
            } finally {
              if (camera != null)
                camera.join();
            }
            if (cameraError != null)
              throw new IOException("Camera failure", cameraError);
          }
        }
      }
      status(selected, stats, "end");
      phase = "end_idle";
      Thread.sleep(7000);
      log("CHAIN COMPLETE");
      msg("Done • IDs 1, 2, 3\nCSV files ready via adb run-as.");
    } finally {
      running = false;
      if (meter != null)
        meter.join();
      for (Port p : opened) p.close();
    }
  }
  static int u(byte[] b, int i) {
    return b[i] & 255;
  }
  static int w(byte[] b, int i) {
    return u(b, i) + 256 * u(b, i + 1);
  }
  static int q(byte[] b, int i) {
    return w(b, i) + 65536 * w(b, i + 2);
  }
  static void set(byte[] b, int i, int x) {
    for (int j = 0; j < 4; j++) b[i + j] = (byte) (x >>> (j * 8));
  }
  static int clamp(int x) {
    return x < 0 ? 0 : Math.min(255, x);
  }
  int rgb(int y, int u, int v) {
    int a = 298 * (y - 16);
    return Color.rgb(clamp((a + 409 * v + 128) >> 8), clamp((a - 100 * u - 208 * v + 128) >> 8),
        clamp((a + 516 * u + 128) >> 8));
  }
  void reset(UsbDeviceConnection c, int addr) {
    c.controlTransfer(2, 1, 0, addr, null, 0, 500);
  }
  void combo() throws Exception {
    UsbDeviceConnection c = mgr.openDevice(dev);
    if (c == null)
      throw new IOException("USB unavailable");
    try (PrintWriter wr = new PrintWriter(openFileOutput("combo.csv", 0))) {
      for (int id : new int[] {0, 1, 3, 4})
        if (!c.claimInterface(dev.getInterface(id), true))
          throw new IOException("Interface busy");
      wr.println("test,type,width,height,target,got_fps,complete,seconds,other_packets,empty_"
          + "packets,p95_ms,max_ms,valid_pct,MB_s,missed_est");
      int[][] tests = {{30, 15, 7}, {30, 30, 7}, {15, 15, 7}, {30, 0, 15}};
      int index = 0;
      for (int[] test : tests) {
        if (cancelled)
          return;
        index++;
        msg("640 × 480   •   " + index + " / 4\nDiepte " + test[0] + " fps   ·   RGB " + test[1]
            + " fps");
        try {
          measure(c, wr, index, test);
        } catch (Exception ex) {
          Log.e("D435Shot", "combo " + ex);
          wr.println(index + ",ERROR," + ex.getClass().getSimpleName());
        }
        wr.flush();
      }
      msg("Camera tests finished. Check combo.csv for results.");
    } finally {
      c.close();
    }
  }
  void measure(UsbDeviceConnection c, PrintWriter wr, int index, int[] test) throws Exception {
    int N = test[1] == 0 ? 1 : 2;
    ArrayList<UsbRequest> rs = new ArrayList<>();
    int size = 640 * 480 * 2;
    int[] f = {1, 4}, n = new int[2], other = new int[2], empty = new int[2], miss = new int[2],
          valid = new int[2], sample = new int[2];
    double[][] times = new double[2][2000];
    long[] first = new long[2], prev = new long[2];
    try {
      for (int j = 0; j < N; j++) {
        UsbEndpoint ep = dev.getInterface(f[j]).getEndpoint(0);
        reset(c, ep.getAddress());
        Thread.sleep(150);
        byte[] b = new byte[48];
        b[0] = 1;
        b[2] = 1;
        b[3] = (byte) (j == 0 ? 4 : 2);
        set(b, 4, 10000000 / test[j]);
        for (int type : new int[] {0, 1, 2}) {
          int r = c.controlTransfer(
              type == 1 ? 161 : 33, type == 1 ? 129 : 1, type == 2 ? 512 : 256, f[j], b, 48, 1200);
          if (r != 48 || q(b, 4) != 10000000 / test[j] || (type == 1 && q(b, 18) != size))
            throw new IOException("Probe " + j + " " + Arrays.toString(b));
        }
        for (int a = 0; a < 5; a++) {
          UsbRequest r = new UsbRequest();
          if (!r.initialize(c, ep))
            throw new IOException("init");
          rs.add(r);
          ByteBuffer buf = ByteBuffer.allocateDirect(size + 1024);
          r.setClientData(buf);
          if (!r.queue(buf))
            throw new IOException("queue");
        }
      }
      long warm = System.nanoTime() + 1800000000L;
      long end = warm + 1000000000L * test[2];
      while (System.nanoTime() < end) {
        UsbRequest r = c.requestWait(2200);
        long now = System.nanoTime();
        int j = r.getEndpoint().getAddress() == 130 ? 0 : 1;
        ByteBuffer b = (ByteBuffer) r.getClientData();
        int len = b.position(), h = b.get(0) & 255;
        if (now >= warm) {
          if (len == size + h && h >= 2 && (b.get(1) & 64) == 0) {
            if (n[j] == 0)
              first[j] = now;
            else {
              double delta = (now - prev[j]) * 1e-6;
              times[j][n[j] - 1] = delta;
              miss[j] += Math.max(0, (int) Math.round(delta * test[j] / 1000) - 1);
            }
            prev[j] = now;
            n[j]++;
            if (action.equals("combo") && index == 3 && n[j] == 38) {
              ByteBuffer read = b.duplicate();
              read.flip();
              read.position(h);
              byte[] pair = new byte[size];
              read.get(pair);
              try (FileOutputStream file = openFileOutput(j == 0 ? "pair.z16" : "pair.yuy", 0)) {
                file.write(pair);
              }
            }
            if (j == 0) {
              for (int i = h; i < len; i += 194) {
                int v = (b.get(i) & 255) + 256 * (b.get(i + 1) & 255);
                if (v > 0 && v < 65535)
                  valid[j]++;
                sample[j]++;
              }
              if (action.equals("combo") && index == 4 && n[j] == 180) {
                byte[] z = new byte[size];
                b.flip();
                b.position(h);
                b.get(z);
                try (FileOutputStream file = openFileOutput("steady.bin", 0)) {
                  file.write(z);
                }
              }
            }
          } else if (len == 0)
            empty[j]++;
          else {
            if (other[j]++ < 3)
              Log.i("D435Shot",
                  "aux " + j + " len=" + len + " head=" + h + " flags=" + (b.get(1) & 255));
          }
        }
        b.clear();
        if (!r.queue(b))
          throw new IOException("queue");
      }
      for (int j = 0; j < N; j++) {
        int k = n[j];
        double dur = (prev[j] - first[j]) * 1e-9;
        double fps = k > 1 ? (k - 1) / dur : 0;
        Arrays.sort(times[j], 0, Math.max(0, k - 1));
        String line = String.format(Locale.US,
            "%d,%s,640,480,%d,%.2f,%d,%.3f,%d,%d,%.2f,%.2f,%s,%.2f,%d", index,
            j == 0 ? "Z16" : "RGB", test[j], fps, k, dur, other[j], empty[j],
            times[j][Math.max(0, (int) Math.ceil((k - 1) * .95) - 1)], times[j][Math.max(0, k - 2)],
            sample[j] > 0 ? String.format(Locale.US, "%.2f", valid[j] * 100. / sample[j]) : "",
            fps * size / 1e6, miss[j]);
        wr.println(line);
        Log.i("D435Shot", line);
      }
    } finally {
      for (UsbRequest r : rs) r.cancel();
      for (UsbRequest r : rs) {
        try {
          c.requestWait(120);
        } catch (Exception e) {
        }
        r.close();
      }
      for (int j = 0; j < N; j++) reset(c, dev.getInterface(f[j]).getEndpoint(0).getAddress());
    }
  }
  void runBench() throws Exception {
    UsbDeviceConnection c = mgr.openDevice(dev);
    if (c == null)
      throw new IOException("USB unavailable");
    try (PrintWriter wr = new PrintWriter(openFileOutput("result.csv", 0))) {
      byte[] d = c.getRawDescriptors();
      int iface = -1, fi = 0;
      String fmt = "";
      List<int[]> opts = new ArrayList<>();
      for (int i = 0; i + 3 < d.length && u(d, i) > 0 && i + u(d, i) <= d.length; i += u(d, i)) {
        int typ = u(d, i + 1), sub = u(d, i + 2);
        if (typ == 4)
          iface = sub;
        if ((iface != 1 && iface != 4) || typ != 36)
          continue;
        if (sub == 16) {
          fi = u(d, i + 3);
          fmt = new String(d, i + 5, 4);
        }
        if (sub == 17 && (fmt.equals("Z16 ") || fmt.equals("YUY2"))) {
          for (int k = 0; k < u(d, i + 21); k++)
            opts.add(
                new int[] {iface, fi, u(d, i + 3), w(d, i + 5), w(d, i + 7), q(d, i + 26 + k * 4)});
        }
      }
      wr.println("type,width,height,target,got_fps,complete,seconds,incomplete,p95_ms,max_ms,valid_"
          + "pct,MB_s,missed_est,status");
      wr.flush();
      int idx = 0;
      for (int f : new int[] {1, 4}) {
        UsbInterface ctrl = dev.getInterface(f == 1 ? 0 : 3), stream = dev.getInterface(f);
        UsbEndpoint ep = stream.getEndpoint(0);
        if (!c.claimInterface(ctrl, true) || !c.claimInterface(stream, true))
          throw new IOException("USB busy");
        for (int[] m : opts) {
          if (m[0] != f)
            continue;
          if (isFinishing() || isDestroyed() || cancelled)
            return;
          String name =
              (f == 1 ? "Z16" : "RGB") + "," + m[3] + "," + m[4] + "," + Math.round(1e7 / m[5]);
          msg("USB-test  " + (++idx) + " / " + opts.size() + "\n" + name + " fps");
          try {
            String res = test(c, ep, m);
            wr.println(name + "," + res);
            Log.i("D435Shot", name + "," + res);
          } catch (Exception e) {
            wr.println(name + ",0,0,0,0,0,0,0,0,0," + e.getClass().getSimpleName());
            Log.e("D435Shot", name + " " + e);
          }
          wr.flush();
        }
        c.releaseInterface(stream);
        c.releaseInterface(ctrl);
      }
      msg("Done  ·  " + idx + " profiles tested");
    } finally {
      c.close();
    }
  }
  String test(UsbDeviceConnection c, UsbEndpoint ep, int[] m) throws Exception {
    int f = m[0], size = m[3] * m[4] * 2;
    reset(c, ep.getAddress());
    Thread.sleep(140);
    byte[] b = new byte[48];
    b[0] = 1;
    b[2] = (byte) m[1];
    b[3] = (byte) m[2];
    set(b, 4, m[5]);
    for (int type : new int[] {0, 1, 2}) {
      int r = c.controlTransfer(
          type == 1 ? 161 : 33, type == 1 ? 129 : 1, type == 2 ? 512 : 256, f, b, 48, 1000);
      if (r != 48 || q(b, 4) != m[5] || u(b, 3) != m[2])
        throw new IOException("Profile mismatch");
    }
    int count = 0, bad = 0, miss = 0, valid = 0, samples = 0;
    long begin = 0, prev = 0, first = 0;
    long start = System.nanoTime();
    double[] times = new double[1600];
    byte[] snap = null;
    UsbRequest[] rs = new UsbRequest[size > 2000000 ? 3 : 4];
    try {
      for (int i = 0; i < rs.length; i++) {
        UsbRequest r = rs[i] = new UsbRequest();
        if (!r.initialize(c, ep))
          throw new IOException("USB init");
        ByteBuffer buf = ByteBuffer.allocateDirect(size + 1024);
        r.setClientData(buf);
        if (!r.queue(buf))
          throw new IOException("queue");
      }
      while (System.nanoTime() - start < 8500000000L) {
        UsbRequest r = c.requestWait(2500);
        long now = System.nanoTime();
        ByteBuffer buf = (ByteBuffer) r.getClientData();
        int n = buf.position(), head = buf.get(0) & 255;
        if (n == head + size && head >= 2 && (buf.get(1) & 64) == 0) {
          if (first == 0)
            first = now;
          if (now - first > 550000000L) {
            if (begin == 0) {
              begin = now;
            } else {
              double delta = (now - prev) * 1e-6;
              times[count - 1] = delta;
              miss += Math.max(0, (int) Math.round(delta / (m[5] * .0001)) - 1);
            }
            prev = now;
            count++;
            if (f == 1) {
              for (int j = head; j < head + size; j += 202) {
                int z = (buf.get(j) & 255) + 256 * (buf.get(j + 1) & 255);
                if (z > 0 && z < 65535)
                  valid++;
                samples++;
              }
              if (now - begin > 1800000000L && snap == null && m[3] >= 640 && m[4] >= 360) {
                snap = new byte[size];
                buf.flip();
                buf.position(head);
                buf.get(snap);
              }
            }
            if (now - begin >= 3200000000L)
              break;
          }
        } else if (begin != 0)
          bad++;
        buf.clear();
        if (!r.queue(buf))
          throw new IOException("queue");
      }
    } finally {
      for (UsbRequest r : rs)
        if (r != null)
          r.cancel();
      for (UsbRequest r : rs)
        if (r != null) {
          try {
            c.requestWait(100);
          } catch (Exception e) {
          }
          r.close();
        }
      reset(c, ep.getAddress());
    }
    if (count < 2)
      throw new IOException("No frames");
    if (snap != null)
      try (FileOutputStream file = openFileOutput(
               "depth" + m[3] + "x" + m[4] + "_" + Math.round(1e7 / m[5]) + ".bin", 0)) {
        file.write(snap);
      }
    Arrays.sort(times, 0, count - 1);
    double sec = (prev - begin) * 1e-9, fps = (count - 1) / sec;
    return String.format(Locale.US, "%.2f,%d,%.3f,%d,%.2f,%.2f,%s,%.2f,%d,OK", fps, count, sec, bad,
        times[(int) Math.ceil((count - 1) * .95) - 1], times[count - 2],
        samples > 0 ? String.format(Locale.US, "%.2f", valid * 100. / samples) : "",
        fps * size / 1e6, miss);
  }
  void capture() throws Exception {
    UsbDeviceConnection c = mgr.openDevice(dev);
    try {
      if (c == null)
        throw new IOException("Cannot open USB device");
      UsbInterface ctrl = dev.getInterface(3), stream = dev.getInterface(4);
      UsbEndpoint ep = stream.getEndpoint(0);
      if (ep.getAddress() != 132)
        throw new IOException("Unknown RGB interface");
      byte[] d = c.getRawDescriptors();
      Log.i("D435Shot", "desc " + d.length);
      int iface = -1, fi = 0;
      String fmt = "";
      List<int[]> opts = new ArrayList<>();
      for (int i = 0; i + 3 < d.length && u(d, i) > 0 && i + u(d, i) <= d.length; i += u(d, i)) {
        int typ = u(d, i + 1), sub = u(d, i + 2);
        if (typ == 4)
          iface = sub;
        if (iface != 4 || typ != 36)
          continue;
        if (sub == 16 || sub == 6) {
          fi = u(d, i + 3);
          fmt = sub == 6 ? "MJPG" : new String(d, i + 5, 4);
        }
        if (sub == 17 || sub == 7) {
          int width = w(d, i + 5), height = w(d, i + 7), iv = q(d, i + 17);
          Log.i("D435Shot",
              "mode " + fmt + " " + fi + " " + u(d, i + 3) + " " + width + "x" + height + " " + iv);
          if ((fmt.equals("YUY2") || fmt.equals("MJPG")) && width >= 320 && width <= 1920) {
            int speed = iv;
            for (int k = 0; k < u(d, i + 21); k++) {
              int fps = q(d, i + 26 + k * 4);
              if (fps > speed)
                speed = fps;
            }
            opts.add(new int[] {fi, u(d, i + 3), width, height, speed, sub == 7 ? 1 : 0});
          }
        }
      }
      opts.sort((a, b) -> Integer.compare(Math.abs(a[2] - 1280), Math.abs(b[2] - 1280)));
      if (!c.claimInterface(ctrl, true) || !c.claimInterface(stream, true))
        throw new IOException("RGB interface busy");
      Bitmap im = null;
      for (int[] mode : opts) {
        try {
          im = frame(c, ep, mode);
          if (im != null)
            break;
        } catch (Exception ex) {
          Log.w("D435Shot", ex.toString());
        }
      }
      if (im == null)
        throw new IOException("No complete RGB frame. Profiles: " + opts.size());
      try (FileOutputStream file = openFileOutput("shot.jpg", 0)) {
        im.compress(Bitmap.CompressFormat.JPEG, 96, file);
      }
      Bitmap result = im;
      runOnUiThread(() -> image.setImageBitmap(result));
      msg("Photo saved  ·  " + im.getWidth() + " × " + im.getHeight());
    } finally {
      if (c != null)
        c.close();
    }
  }
  Bitmap frame(UsbDeviceConnection c, UsbEndpoint ep, int[] m) throws Exception {
    c.controlTransfer(2, 1, 0, ep.getAddress(), null, 0, 500);
    Thread.sleep(150);
    int W = m[2], H = m[3], size = W * H * 2;
    msg("Capturing RGB  ·  " + W + " × " + H);
    byte[] len = new byte[2];
    int ret = c.controlTransfer(161, 133, 256, 4, len, 2, 700);
    int L = ret == 2 ? w(len, 0) : 34;
    if (L < 26 || L > 48)
      L = 34;
    byte[] b = new byte[L];
    b[0] = 1;
    b[2] = (byte) m[0];
    b[3] = (byte) m[1];
    set(b, 4, m[4]);
    for (int type : new int[] {0, 1, 2}) {
      int r = c.controlTransfer(
          type == 1 ? 161 : 33, type == 1 ? 129 : 1, type == 2 ? 512 : 256, 4, b, L, 1000);
      Log.i("D435Shot", "ctrl " + type + " r=" + r + " L=" + L + " " + Arrays.toString(b));
      if (r < 0)
        return null;
    }

    int frames = 0;
    long start = SystemClock.elapsedRealtime();
    UsbRequest[] requests = new UsbRequest[3];
    try {
      for (int i = 0; i < requests.length; i++) {
        UsbRequest r = requests[i] = new UsbRequest();
        r.initialize(c, ep);
        ByteBuffer buf = ByteBuffer.allocateDirect(size + 1024);
        r.setClientData(buf);
        if (!r.queue(buf))
          throw new IOException("queue failed");
      }
      while (SystemClock.elapsedRealtime() - start < 4200) {
        UsbRequest r = c.requestWait(1400);
        ByteBuffer buf = (ByteBuffer) r.getClientData();
        int n = buf.position(), head = buf.get(0) & 255;
        if (frames < 3)
          Log.i("D435Shot", "read " + n + " head " + head + " flags " + (buf.get(1) & 255));
        if (n == head + size && (buf.get(1) & 64) == 0 && ++frames >= 5
            && SystemClock.elapsedRealtime() - start > 850) {
          byte[] pix = new byte[size];
          buf.flip();
          buf.position(head);
          buf.get(pix);
          int[] colors = new int[W * H];
          for (int i = 0; i < size; i += 4) {
            int U = u(pix, i + 1) - 128, V = u(pix, i + 3) - 128;
            colors[i / 2] = rgb(u(pix, i), U, V);
            colors[i / 2 + 1] = rgb(u(pix, i + 2), U, V);
          }
          return Bitmap.createBitmap(colors, W, H, Bitmap.Config.ARGB_8888);
        }

        buf.clear();
        r.queue(buf);
      }
    } finally {
      for (UsbRequest r : requests)
        if (r != null)
          r.cancel();
      for (UsbRequest r : requests)
        if (r != null) {
          try {
            c.requestWait(100);
          } catch (Exception e) {
          }
          r.close();
        }
      c.controlTransfer(2, 1, 0, ep.getAddress(), null, 0, 500);
    }
    return null;
  }
}
