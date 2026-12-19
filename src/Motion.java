package nl.robot.d435shot;

import static nl.robot.d435shot.Bus.u;
import static nl.robot.d435shot.Bus.word;

import java.io.IOException;
import java.io.PrintWriter;

/** One externally armed, low-speed excursion per servo. No EEPROM writes. */
final class Motion {
  private final Shot.Port port;
  private final Shot screen;
  private final PrintWriter csv;

  Motion(Shot.Port port, Shot screen, PrintWriter csv) {
    this.port = port;
    this.screen = screen;
    this.csv = csv;
  }
  private byte[] get(int id, int address, int n) throws IOException {
    byte[] b = port.read(id, address, n, 35);
    if (b == null || b[0] != 0)
      throw new IOException("Telemetry failure on ID " + id);
    return b;
  }
  private void write(int id, int address, int... data) throws IOException {
    if (id < 1 || id > 3
        || !((address == 40 && data.length == 1 && data[0] == 0)
            || (address == 40 && data.length == 8 && data[0] == 1)
            || (address == 42 && data.length == 2)))
      throw new IOException("Rejected register write");
    int n = data.length;
    byte[] cmd = new byte[n + 7];
    cmd[0] = cmd[1] = -1;
    cmd[2] = (byte) id;
    cmd[3] = (byte) (n + 3);
    cmd[4] = 3;
    cmd[5] = (byte) address;
    int sum = id + n + 6 + address;
    for (int i = 0; i < n; i++) {
      cmd[i + 6] = (byte) data[i];
      sum += data[i];
    }
    cmd[n + 6] = (byte) ~sum;
    if (port.conn.bulkTransfer(port.out, cmd, cmd.length, 50) != cmd.length)
      throw new IOException("Write failed");
    byte[] buf = new byte[64];
    int got = port.conn.bulkTransfer(port.in, buf, 64, 35);
    byte[] ack = Bus.response(buf, got, id, 0);
    if (ack == null || ack[0] != 0)
      throw new IOException("No valid acknowledgement from " + id);
  }
  private void stop(int id) throws IOException {
    for (int i = 0; i < 3; i++) {
      try {
        write(id, 40, 0);
      } catch (IOException ignored) {
      }
      try {
        if (u(get(id, 40, 1), 1) == 0)
          return;
      } catch (IOException ignored) {
      }
    }
    throw new IOException("STOP NOT CONFIRMED. Disconnect motor supply.");
  }
  private void live() throws IOException {
    if (screen.cancelled || screen.isDestroyed() || !screen.foreground)
      throw new IOException("Cancelled");
  }
  private int sample(int id, String step, int target, long start) throws IOException {
    long t = System.nanoTime();
    byte[] b = get(id, 56, 15);
    long us = (System.nanoTime() - t) / 1000;
    int pos = word(b, 1), v = u(b, 7), temp = u(b, 8), raw = word(b, 14) & 32767;
    csv.println(id + "," + step + "," + (t - start) / 1000 + "," + target + "," + pos + ","
        + word(b, 3) + "," + word(b, 5) + "," + raw + "," + v + "," + temp + "," + u(b, 11) + ","
        + us);
    if (pos > 4095 || v < 44 || v > 55 || temp > 42 || raw > 90)
      throw new IOException("Limit on ID " + id);
    return pos;
  }
  private int ready(int id) throws Exception {
    live();
    byte[] cfg = get(id, 3, 31);
    if (word(cfg, 1) != 777 || u(cfg, 3) != id || word(cfg, 7) != 0 || word(cfg, 9) != 4095
        || u(cfg, 31) != 0 || u(get(id, 40, 1), 1) != 0)
      throw new IOException("Expected an idle STS3215 in position mode on ID " + id);
    int ref = word(get(id, 56, 2), 1);
    for (int i = 0; i < 10; i++) {
      byte[] b = get(id, 56, 15);
      if (Math.abs(word(b, 1) - ref) > 2 || word(b, 3) != 0 || u(b, 7) < 46 || u(b, 7) > 55
          || u(b, 8) > 40)
        throw new IOException("Unstable start on " + id);
      Thread.sleep(12);
    }
    return ref;
  }
  void run() throws Exception {
    csv.println("id,stage,relative_us,goal,position,speed_raw,load_raw,current_raw,decivolts,temp_"
                + "C,moving,read_us");
    int[] initial = new int[4];
    for (int id = 1; id <= 3; id++) initial[id] = ready(id);
    screen.msg("20° test • clear all three shafts.\nOne motor at a time. Stop cuts torque on the "
               + "active motor.");
    Thread.sleep(3000);
    for (int id = 1; id <= 3; id++) {
      int origin = ready(id);
      if (Math.abs(origin - initial[id]) > 4)
        throw new IOException("Shaft moved before test");
      int delta = origin <= 3840 ? 228 : -228;
      long t = System.nanoTime();
      sample(id, "initial", origin, t);
      screen.msg("ID " + id + " • " + origin + " → " + (origin + delta) + " → " + origin);
      live();
      try {
        write(id, 40, 1, 5, origin & 255, origin >> 8, 0, 0, 150, 0);
        if (u(get(id, 40, 1), 1) != 1)
          throw new IOException("Enable failed");
        for (int pass = 0; pass < 2; pass++) {
          int achieved = origin;
          for (int k = 1; k <= 40; k++) {
            live();
            int step = Math.min(30, k);
            int goal = origin + (int) Math.round(delta * (pass == 0 ? step : 30 - step) / 30.);
            if (k <= 30)
              write(id, 42, goal & 255, goal >> 8);
            Thread.sleep(65);
            achieved = sample(id, pass == 0 ? "out" : "back", goal, t);
            if (Math.abs(achieved - goal) > 42)
              throw new IOException("Tracking error on " + id);
          }
          Shot.log("Endpoint " + id + " " + pass + " " + achieved);
          if (Math.abs(achieved - (pass == 0 ? origin + delta : origin)) > 12)
            throw new IOException("Endpoint error");
        }
      } finally {
        stop(id);
        csv.flush();
      }
      Thread.sleep(350);
      int end = sample(id, "released", origin, t);
      csv.flush();
      Shot.log("Torque off " + id + " at " + end);
    }
    screen.msg("Test complete • torque off verified on IDs 1, 2 and 3.");
  }
}
