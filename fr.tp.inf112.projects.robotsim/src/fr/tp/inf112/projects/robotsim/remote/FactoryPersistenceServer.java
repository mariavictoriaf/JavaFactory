package fr.tp.inf112.projects.robotsim.remote;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.ObjectInputFilter;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.logging.Level;
import java.util.logging.Logger;

import fr.tp.inf112.projects.robotsim.model.Factory;
import fr.tp.inf112.projects.robotsim.model.FactoryPersistenceManager;

/**
 * Persistence server: saves the factory models in files of its working directory and sends them back.
 * The type of the received object tells what to do: a String is the name of a model to read, a Factory is a
 * model to save and a ListFilesRequest asks for the names of the model files.
 */
public class FactoryPersistenceServer {

	private static final Logger LOGGER = Logger.getLogger(FactoryPersistenceServer.class.getName());

	public static final int DEFAULT_PORT = 8889;

	public static final String FACTORY_FILE_EXTENSION = "factory";

	private static final int CLIENT_TIMEOUT = 10000;

	// the server must not deserialize any class, only the ones of the simulator and of the JDK
	private static final ObjectInputFilter REQUEST_FILTER =
		ObjectInputFilter.Config.createFilter("fr.tp.inf112.**;java.lang.**;java.util.**;!*");

	private final int port;

	// the original persistence layer, without canvas chooser
	private final FactoryPersistenceManager persistenceManager = new FactoryPersistenceManager(null);

	public FactoryPersistenceServer(final int port) {
		this.port = port;
	}

	public static void main(final String[] args) {
		int port = DEFAULT_PORT;

		if (args.length > 0) {
			try {
				port = Integer.parseInt(args[0]);
			}
			catch (final NumberFormatException ex) {
				LOGGER.warning("Invalid port '" + args[0] + "'. The default port " + DEFAULT_PORT + " is used.");
			}
		}

		new FactoryPersistenceServer(port).run();
	}

	public void run() {
		try (final ServerSocket serverSocket = new ServerSocket(port)) {
			LOGGER.info("Persistence server waiting for clients on port " + port + ". Models are stored in " + Path.of("").toAbsolutePath() + ".");

			while (true) {
				try (final Socket clientSocket = serverSocket.accept()) {
					serve(clientSocket);
				}
				catch (final IOException ex) {
					// go on with the other clients
					LOGGER.log(Level.WARNING, "Problem while serving a client.", ex);
				}
			}
		}
		catch (final IOException ex) {
			LOGGER.log(Level.SEVERE, "The server could not listen on port " + port + ". Is another server already running?", ex);
		}
	}

	private void serve(final Socket clientSocket)
	throws IOException {
		clientSocket.setSoTimeout(CLIENT_TIMEOUT);

		final ObjectOutputStream output = new ObjectOutputStream(clientSocket.getOutputStream());
		output.flush();
		final ObjectInputStream input = new ObjectInputStream(clientSocket.getInputStream());
		input.setObjectInputFilter(REQUEST_FILTER);

		Object answer;

		try {
			answer = process(input.readObject());
		}
		catch (final IOException | ClassNotFoundException | RuntimeException ex) {
			LOGGER.log(Level.WARNING, "Request refused.", ex);
			answer = new IOException("Invalid request: " + ex.getMessage());
		}

		output.writeObject(answer);
		output.flush();

		// the answer is complete, then wait for the client to close its side of the connection,
		// otherwise the connection can be reset before the client has read the answer
		clientSocket.shutdownOutput();
		
		final InputStream rawInput = clientSocket.getInputStream();
		final byte[] buffer = new byte[4096];
		
		while (rawInput.read(buffer) != -1) {
			// ignore the rest of the request
		}
	}

	private Object process(final Object request) {
		try {
			if (request instanceof String) {
				final String fileName = checkFileName((String) request);
				LOGGER.info("Reading the model '" + fileName + "'.");

				if (!new File(fileName).isFile()) {
					throw new IOException("The model '" + fileName + "' does not exist on the server.");
				}

				return persistenceManager.read(fileName);
			}

			if (request instanceof Factory) {
				final Factory factory = (Factory) request;
				final String fileName = checkFileName(factory.getId());
				LOGGER.info("Saving the model '" + fileName + "'.");

				persistenceManager.persist(factory);

				return Boolean.TRUE;
			}

			if (request instanceof ListFilesRequest) {
				final String[] fileNames = listFactoryFiles();
				LOGGER.info("Sending the list of the " + fileNames.length + " model(s) of the server.");

				return fileNames;
			}

			throw new IOException("Unsupported request: " + (request == null ? "null" : request.getClass().getName()));
		}
		catch (final IOException | RuntimeException ex) {
			LOGGER.log(Level.WARNING, "The request could not be processed.", ex);

			// only the message, not the stack trace
			return new IOException(ex.getMessage());
		}
	}

	// the file must be directly in the working directory, no "../../something"
	private String checkFileName(final String fileName)
	throws IOException {
		if (fileName == null || fileName.isEmpty()) {
			throw new IOException("The model has no file name.");
		}

		if (fileName.indexOf('/') >= 0 || fileName.indexOf('\\') >= 0) {
			throw new IOException("Invalid file name '" + fileName + "': it must not contain any directory.");
		}

		if (!fileName.endsWith("." + FACTORY_FILE_EXTENSION)) {
			throw new IOException("Invalid file name '" + fileName + "': it must end with '." + FACTORY_FILE_EXTENSION + "'.");
		}

		return fileName;
	}

	private String[] listFactoryFiles() {
		final File[] files = new File(".").listFiles(file -> file.isFile() && file.getName().endsWith("." + FACTORY_FILE_EXTENSION));

		if (files == null) {
			return new String[0];
		}

		final String[] fileNames = new String[files.length];

		for (int i = 0; i < files.length; i++) {
			fileNames[i] = files[i].getName();
		}

		Arrays.sort(fileNames);

		return fileNames;
	}
}
