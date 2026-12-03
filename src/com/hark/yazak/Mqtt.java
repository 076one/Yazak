package com.hark.yazak;

import java.io.*;
import java.net.*;
import javax.net.ssl.*;

/** Minimal MQTT 3.1.1 client (QoS 0/1, retain, LWT, persistent session). */
public class Mqtt {
    public interface Listener {
        void onMessage(String topic, byte[] payload, boolean retained);
        void onLost(String why);
    }

    Socket sock; InputStream in; OutputStream out;
    volatile boolean alive = false;
    Listener L; int pid = 1; final Object wl = new Object();
    long lastIn = 0;

    public Mqtt(Listener l) { L = l; }

    static byte[] str(String s) throws Exception {
        byte[] b = s.getBytes("UTF-8");
        byte[] r = new byte[b.length + 2]; r[0] = (byte) (b.length >> 8); r[1] = (byte) b.length;
        System.arraycopy(b, 0, r, 2, b.length); return r;
    }

    void packet(int type, byte[] body) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write(type);
        int len = body.length;
        do { int d = len % 128; len /= 128; if (len > 0) d |= 128; o.write(d); } while (len > 0);
        o.write(body);
        synchronized (wl) { out.write(o.toByteArray()); out.flush(); }
    }

    public int connectTimeout = 12000;

    public void connect(String host, int port, boolean tls, String clientId, boolean clean,
                        String willTopic, byte[] willMsg, String user, String pass) throws Exception {
        connect(host, port, tls, null, clientId, clean, willTopic, willMsg, user, pass);
    }

    public void connect(String host, int port, boolean tls, String wsPath, String clientId, boolean clean,
                        String willTopic, byte[] willMsg, String user, String pass) throws Exception {
        Socket s = new Socket();
        s.connect(new InetSocketAddress(host, port), connectTimeout);
        s.setSoTimeout(connectTimeout);
        if (tls) {
            SSLSocket ss = (SSLSocket) ((SSLSocketFactory) SSLSocketFactory.getDefault()).createSocket(s, host, port, true);
            ss.startHandshake(); s = ss;
        }
        s.setTcpNoDelay(true);
        sock = s; in = new BufferedInputStream(s.getInputStream()); out = s.getOutputStream();
        if (wsPath != null) wsHandshake(host, port, wsPath);
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        b.write(str("MQTT")); b.write(4);
        int flags = clean ? 2 : 0;
        if (willTopic != null) flags |= 4 | 0x20 | 0x08; // will, will retain, will qos1
        if (user != null) flags |= 0x80;
        if (pass != null) flags |= 0x40;
        b.write(flags); b.write(0); b.write(45); // keepalive 45s
        b.write(str(clientId));
        if (willTopic != null) {
            b.write(str(willTopic)); b.write(willMsg.length >> 8); b.write(willMsg.length & 255); b.write(willMsg);
        }
        if (user != null) b.write(str(user));
        if (pass != null) b.write(str(pass));
        packet(0x10, b.toByteArray());
        int t = in.read(); if (t != 0x20) throw new IOException("Bad CONNACK");
        in.read(); in.read(); int rc = in.read();
        if (rc != 0) throw new IOException("Server refused (" + rc + ")");
        sock.setSoTimeout(0);
        alive = true; lastIn = System.currentTimeMillis();
        new Thread(new Runnable() { public void run() { readLoop(); } }).start();
        new Thread(new Runnable() { public void run() { pingLoop(); } }).start();
    }

    void wsHandshake(String host, int port, String path) throws IOException {
        byte[] k = new byte[16]; new java.util.Random().nextBytes(k);
        String key = android.util.Base64.encodeToString(k, android.util.Base64.NO_WRAP);
        String req = "GET " + path + " HTTP/1.1\r\nHost: " + host + ":" + port + "\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n" +
                "Sec-WebSocket-Key: " + key + "\r\nSec-WebSocket-Version: 13\r\nSec-WebSocket-Protocol: mqtt\r\nUser-Agent: Mozilla/5.0\r\n\r\n";
        out.write(req.getBytes("UTF-8")); out.flush();
        StringBuilder hdr = new StringBuilder();
        while (!hdr.toString().endsWith("\r\n\r\n")) { int c = in.read(); if (c < 0) throw new IOException("WS closed"); hdr.append((char) c); if (hdr.length() > 8000) throw new IOException("WS bad reply"); }
        if (!hdr.toString().startsWith("HTTP/1.1 101")) throw new IOException("WS refused: " + hdr.toString().split("\r\n")[0]);
        final InputStream raw = in; final OutputStream rawOut = out;
        out = new OutputStream() {
            final java.util.Random rnd = new java.util.Random();
            public void write(int b) throws IOException { write(new byte[]{(byte) b}, 0, 1); }
            public void write(byte[] b, int off, int len) throws IOException {
                ByteArrayOutputStream f = new ByteArrayOutputStream();
                f.write(0x82);
                if (len < 126) f.write(0x80 | len);
                else if (len < 65536) { f.write(0x80 | 126); f.write(len >> 8); f.write(len & 255); }
                else { f.write(0x80 | 127); for (int i = 7; i >= 0; i--) f.write(i > 3 ? 0 : (len >> (8 * i)) & 255); }
                byte[] m = new byte[4]; rnd.nextBytes(m); f.write(m);
                for (int i = 0; i < len; i++) f.write(b[off + i] ^ m[i & 3]);
                rawOut.write(f.toByteArray());
            }
            public void flush() throws IOException { rawOut.flush(); }
        };
        in = new InputStream() {
            byte[] buf = new byte[0]; int pos = 0;
            int rd() throws IOException { int c = raw.read(); if (c < 0) throw new IOException("closed"); return c; }
            boolean fill() throws IOException {
                while (pos >= buf.length) {
                    int b0 = rd(), b1 = rd(); int op = b0 & 15;
                    long len = b1 & 127;
                    if (len == 126) len = (rd() << 8) | rd();
                    else if (len == 127) { len = 0; for (int i = 0; i < 8; i++) len = (len << 8) | rd(); }
                    byte[] mask = null; if ((b1 & 128) != 0) { mask = new byte[4]; for (int i = 0; i < 4; i++) mask[i] = (byte) rd(); }
                    byte[] d = new byte[(int) len]; int g = 0;
                    while (g < len) { int n = raw.read(d, g, (int) len - g); if (n < 0) throw new IOException("closed"); g += n; }
                    if (mask != null) for (int i = 0; i < d.length; i++) d[i] ^= mask[i & 3];
                    if (op == 8) return false;
                    if (op == 9) { synchronized (wl) { rawOut.write(new byte[]{(byte) 0x8A, (byte) 0x80, 0, 0, 0, 0}); rawOut.flush(); } continue; }
                    if (op == 10) continue;
                    buf = d; pos = 0;
                }
                return true;
            }
            public int read() throws IOException { if (!fill()) return -1; return buf[pos++] & 255; }
            public int read(byte[] b, int off, int len) throws IOException {
                if (len == 0) return 0; if (!fill()) return -1;
                int n = Math.min(len, buf.length - pos); System.arraycopy(buf, pos, b, off, n); pos += n; return n;
            }
        };
    }

    void readLoop() {
        try {
            while (alive) {
                int h = in.read(); if (h < 0) throw new IOException("closed");
                int mul = 1, len = 0, d;
                do { d = in.read(); if (d < 0) throw new IOException("closed"); len += (d & 127) * mul; mul *= 128; } while ((d & 128) != 0);
                byte[] body = new byte[len]; int got = 0;
                while (got < len) { int n = in.read(body, got, len - got); if (n < 0) throw new IOException("closed"); got += n; }
                lastIn = System.currentTimeMillis();
                int type = h >> 4;
                if (type == 3) {
                    int qos = (h >> 1) & 3; boolean ret = (h & 1) == 1;
                    int tl = ((body[0] & 255) << 8) | (body[1] & 255);
                    String topic = new String(body, 2, tl, "UTF-8");
                    int p = 2 + tl;
                    if (qos > 0) {
                        int id = ((body[p] & 255) << 8) | (body[p + 1] & 255); p += 2;
                        packet(0x40, new byte[]{(byte) (id >> 8), (byte) id});
                    }
                    byte[] pl = new byte[len - p]; System.arraycopy(body, p, pl, 0, pl.length);
                    try { L.onMessage(topic, pl, ret); } catch (Throwable e) { }
                }
            }
        } catch (Exception e) {
            if (alive) { alive = false; close(); L.onLost(e.getMessage()); }
        }
    }

    void pingLoop() {
        while (alive) {
            try { Thread.sleep(20000); } catch (Exception e) { }
            if (!alive) break;
            try {
                packet(0xC0, new byte[0]);
                if (System.currentTimeMillis() - lastIn > 70000) throw new IOException("timeout");
            } catch (Exception e) {
                if (alive) { alive = false; close(); L.onLost("timeout"); }
            }
        }
    }

    synchronized int nextId() { pid = pid % 65000 + 1; return pid; }

    public void subscribe(String topic, int qos) throws Exception {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        int id = nextId(); b.write(id >> 8); b.write(id & 255); b.write(str(topic)); b.write(qos);
        packet(0x82, b.toByteArray());
    }

    public void unsubscribe(String topic) throws Exception {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        int id = nextId(); b.write(id >> 8); b.write(id & 255); b.write(str(topic));
        packet(0xA2, b.toByteArray());
    }

    public void publish(String topic, byte[] pl, int qos, boolean retain) throws Exception {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        b.write(str(topic));
        if (qos > 0) { int id = nextId(); b.write(id >> 8); b.write(id & 255); }
        b.write(pl);
        packet(0x30 | (qos << 1) | (retain ? 1 : 0), b.toByteArray());
    }

    public void disconnect() {
        try { if (alive) packet(0xE0, new byte[0]); } catch (Exception e) { }
        alive = false; close();
    }

    void close() { try { sock.close(); } catch (Exception e) { } }
}
