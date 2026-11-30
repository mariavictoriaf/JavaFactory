package fr.tp.inf112.projects.robotsim.hello;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.logging.Level;
import java.util.logging.Logger;

/** "Hello World" server: answers "I received " + message + "! " to its clients. */
public class HelloServer {

	private static final Logger LOGGER = Logger.getLogger(HelloServer.class.getName());

	public static final int PORT = 8888;

	// time to wait for the message of a client (ms)
	private static final int CLIENT_TIMEOUT = 10000;

	public static void main(final String[] args) {
		try (final ServerSocket serverSocket = new ServerSocket(PORT)) {
			LOGGER.info("Hello server waiting for clients on port " + PORT + "...");

			while (true) {
				try (final Socket clientSocket = serverSocket.accept()) {
					serve(clientSocket);
				}
				catch (final IOException | ClassNotFoundException ex) {
					// go on with the other clients
					LOGGER.log(Level.WARNING, "Problem while serving a client.", ex);
				}
			}
		}
		catch (final IOException ex) {
			LOGGER.log(Level.SEVERE, "The server could not listen on port " + PORT + ". Is another server already running?", ex);
		}
	}

	private static void serve(final Socket clientSocket)
	throws IOException, ClassNotFoundException {
		clientSocket.setSoTimeout(CLIENT_TIMEOUT);

		// output stream first and flushed, otherwise client and server wait for each other
		final ObjectOutputStream output = new ObjectOutputStream(clientSocket.getOutputStream());
		output.flush();
		final ObjectInputStream input = new ObjectInputStream(clientSocket.getInputStream());

		final String message = (String) input.readObject();
		LOGGER.info("Message received from the client: '" + message + "'");

		output.writeObject("I received " + message + "! ");
		output.flush();
	}
}
