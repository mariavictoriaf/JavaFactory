package fr.tp.inf112.projects.robotsim.remote;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;

/** Sends a request to the persistence server and returns its answer, with one connection per request. */
public class PersistenceClient {

	private static final int CONNECT_TIMEOUT = 5000;

	private static final int ANSWER_TIMEOUT = 30000;

	private final String host;

	private final int port;

	public PersistenceClient(final String host,
							 final int port) {
		this.host = host;
		this.port = port;
	}

	public Object sendRequest(final Object request)
	throws IOException {
		try (final Socket socket = new Socket()) {
			socket.connect(new InetSocketAddress(host, port), CONNECT_TIMEOUT);
			socket.setSoTimeout(ANSWER_TIMEOUT);

			// output stream first, like in the HelloServer
			final ObjectOutputStream output = new ObjectOutputStream(socket.getOutputStream());
			output.flush();
			final ObjectInputStream input = new ObjectInputStream(socket.getInputStream());

			output.writeObject(request);
			output.flush();

			final Object answer = input.readObject();

			// the server sends an exception when there is a problem
			if (answer instanceof Exception) {
				throw new IOException("The server reported a problem: " + ((Exception) answer).getMessage());
			}

			return answer;
		}
		catch (final ClassNotFoundException ex) {
			throw new IOException("Unexpected answer from the server on " + host + ":" + port + ".", ex);
		}
	}
}
