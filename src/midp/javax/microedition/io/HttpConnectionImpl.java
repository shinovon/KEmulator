package javax.microedition.io;

import emulator.AppSettings;
import emulator.Connections;
import emulator.Emulator;
import emulator.Settings;

import java.io.*;
import java.net.ConnectException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class HttpConnectionImpl implements HttpConnection {
	HttpURLConnection connection;
	private String url;
	private int state;
	private int headerOffset;
	private Map<String, String> requestHeaders = new HashMap<>();
	private Map<String, List<String>> requestProperties;

	private void method134(final String s) {
		if (this.url.startsWith("http://10.0.0.172")) {
			try {
				final String substring = this.url.substring("http://10.0.0.172".length());
				String s2 = "http://" + s + "/";
				final int index;
				if ((index = substring.indexOf(47)) != -1) {
					s2 += substring.substring(index + 1);
				}
				Emulator.getEmulator().getLogStream().println("update Connect to: " + s2);
				(this.connection = (HttpURLConnection) new URL(s2).openConnection()).setDoInput(true);
				this.connection.setDoOutput(true);
			} catch (IOException ignored) {}
		}
	}

	public HttpConnectionImpl(String url) throws IOException {
		super();
		this.url = url;
		this.connection = (HttpURLConnection) new URL(url).openConnection();
		connection.setInstanceFollowRedirects(false);
		connection.setDoInput(true);
		connection.setDoOutput(true);
	}

	public final String getURL() {
		return this.connection.getURL().toString();
	}

	public final String getProtocol() {
		return this.connection.getURL().getProtocol();
	}

	public final String getHost() {
		return this.connection.getURL().getHost();
	}

	public final String getFile() {
		return this.connection.getURL().getFile();
	}

	public final String getRef() {
		return this.connection.getURL().getRef();
	}

	public final String getQuery() {
		return this.connection.getURL().getQuery();
	}

	public final int getPort() {
		return this.connection.getURL().getPort();
	}

	public final String getRequestMethod() {
		if (this.connection == null) {
			return "GET";
		}
		return this.connection.getRequestMethod();
	}

	public final void setRequestMethod(final String requestMethod) throws IOException {
		if (this.connection != null) {
			this.connection.setRequestMethod(requestMethod);
		}
	}

	public final String getRequestProperty(final String s) {
		try {
			return this.connection.getRequestProperty(s);
		} catch (IllegalStateException e) {
			return requestHeaders.get(s);
		}
	}

	public final void setRequestProperty(final String s, final String s2) throws IOException {
		if ("X-Online-Host".equalsIgnoreCase(s)) {
			method134(s2);
		}
		if ("Connection".equalsIgnoreCase(s) || "Host".equalsIgnoreCase(s) || "Transfer-Encoding".equalsIgnoreCase(s)) {
			return;
		}
		connection.setRequestProperty(s, s2);
		requestHeaders.put(s, s2);
	}

	private void connect() throws IOException {
		if (state != 0) return;
		state = 1;
		try {
			if (getRequestProperty("User-Agent") == null) {
				if (Emulator.httpUserAgent != null) {
					setRequestProperty("User-Agent", Emulator.httpUserAgent);
				} else {
					setRequestProperty("User-Agent",
							AppSettings.microeditionPlatform + " (KEmulator/" + Emulator.version + "; Profile/MIDP-2.1 Configuration/CLDC-1.1)");
				}
			}
		} catch (Exception ignored) {}
		Connections.httpRequest(this, requestProperties != null ? requestProperties : connection.getRequestProperties());
		connection.connect();
		Connections.httpResponse(this, connection.getHeaderFields());
		try {
			headerOffset = connection.getHeaderFieldKey(0) == null && connection.getHeaderFieldKey(1) != null ? 1 : 0;
		} catch (Exception ignored) {}
	}

	public final int getResponseCode() throws IOException {
		if (Settings.networkNotAvailable) {
			return 502;
		}
		if (this.connection == null) {
			return 200;
		}
		connect();
		try {
			return this.connection.getResponseCode();
		} catch (ConnectException e) {
			throw new IOException(e);
		}
	}

	public final String getResponseMessage() throws IOException {
		connect();
		if (this.connection == null) {
			return "OK";
		}
		return this.connection.getResponseMessage();
	}

	public final long getExpiration() throws IOException {
		connect();
		return this.connection.getExpiration();
	}

	public final long getDate() throws IOException {
		connect();
		return this.connection.getDate();
	}

	public final long getLastModified() throws IOException {
		connect();
		return this.connection.getLastModified();
	}

	public final String getHeaderField(final String s) throws IOException {
		connect();
		return this.connection.getHeaderField(s);
	}

	public final int getHeaderFieldInt(final String s, final int n) throws IOException {
		connect();
		return this.connection.getHeaderFieldInt(s, n);
	}

	public final long getHeaderFieldDate(final String s, final long n) throws IOException {
		connect();
		return this.connection.getHeaderFieldDate(s, n);
	}

	public final String getHeaderField(final int n) throws IOException {
		connect();
		return this.connection.getHeaderField(n + headerOffset);
	}

	public final String getHeaderFieldKey(final int n) throws IOException {
		connect();
		return this.connection.getHeaderFieldKey(n + headerOffset);
	}

	public final void close() throws IOException {
		if (state == 2) return;
		state = 2;
		connection.disconnect();
	}

	public final String getType() {
		try {
			connect();
			return this.connection.getContentType();
		} catch (IOException e) {
			return null;
		}
	}

	public final String getEncoding() {
		try {
			connect();
			return this.connection.getContentEncoding();
		} catch (IOException e) {
			return null;
		}
	}

	public final long getLength() {
		try {
			connect();
			return this.connection.getContentLength();
		} catch (IOException e) {
			return -1;
		}
	}

	public final DataInputStream openDataInputStream() throws IOException {
		return new DataInputStream(this.openInputStream());
	}

	public final InputStream openInputStream() throws IOException {
		if (state == 2) throw new IOException();
		connect();
		try {
			return this.connection.getInputStream();
		} catch (IOException e) {
			InputStream i = this.connection.getErrorStream();
			if(i != null) return i;
			throw e;
		}
	}

	public final DataOutputStream openDataOutputStream() throws IOException {
		return new DataOutputStream(this.openOutputStream());
	}

	public final OutputStream openOutputStream() throws IOException {
		if (state != 0) throw new IOException();
		requestProperties = connection.getRequestProperties();
		try {
			return this.connection.getOutputStream();
		} catch (Exception ex) {
			throw new IOException(ex.toString());
		}
	}
}
