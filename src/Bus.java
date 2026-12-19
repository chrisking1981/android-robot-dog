package nl.robot.d435shot;

import java.util.Arrays;

/** Stateless Feetech packet helpers. Only read and synchronous read requests. */
final class Bus {
  static int u(byte[] b, int i) {
    return b[i] & 255;
  }
  static int word(byte[] b, int i) {
    return u(b, i) | u(b, i + 1) << 8;
  }
  static byte[] read(int id, int addr, int size) {
    if (id < 0 || id > 253 || addr < 0 || addr > 255 || size < 1 || size > 100)
      throw new IllegalArgumentException();
    return new byte[] {
        -1, -1, (byte) id, 4, 2, (byte) addr, (byte) size, (byte) ~(id + 6 + addr + size)};
  }
  static byte[] syncPosition() {
    return new byte[] {
        -1, -1, -2, 7, (byte) 0x82, 56, 2, 1, 2, 3, (byte) ~(254 + 7 + 130 + 56 + 2 + 1 + 2 + 3)};
  }
  static byte[] response(byte[] buf, int n, int id, int len) {
    for (int k = 0; k + len + 6 <= n; k++) {
      if (u(buf, k) != 255 || u(buf, k + 1) != 255 || u(buf, k + 2) != id
          || u(buf, k + 3) != len + 2)
        continue;
      int sum = 0;
      for (int j = k + 2; j < k + 6 + len; j++) sum += u(buf, j);
      if ((sum & 255) == 255)
        return Arrays.copyOfRange(buf, k + 4, k + 5 + len);
    }
    return null;
  }
}
