package fr.tp.inf112.projects.robotsim.hello;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.Socket;
import java.util.logging.Level;
import java.util.logging.Logger;

/** "Hello World" client: sends a message to the HelloServer and logs the answer. */
public class HelloClient {

	private static final Logger LOGGER = Logger.getLogger(HelloClient.class.getName());

	private static final String HOST = "localhost";

	public static void main(final String[] args) {
		final String message = args.length > 0 ? String.join(" ", args) : "Hello World";

		try (final Socket socket = new Socket(HOST, HelloServer.PORT)) {
			// output stream first, like in the server
			final ObjectOutputStream output = new ObjectOutputStream(socket.getOutputStream());
			output.flush();
			final ObjectInputStream input = new ObjectInputStream(socket.getInputStream());

			LOGGER.info("Sending the message '" + message + "' to the server...");
			output.writeObject(message);
			output.flush();

			final String answer = (String) input.readObject();
			LOGGER.info("Answer of the server: '" + answer + "'");
		}
		catch (final IOException | ClassNotFoundException ex) {
			LOGGER.log(Level.SEVERE, "Could not talk to the server on " + HOST + ":" + HelloServer.PORT + ". Is it running?", ex);
		}
	}
}
