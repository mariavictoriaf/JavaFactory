package fr.tp.inf112.projects.robotsim.app;

import java.awt.Component;
import java.util.Arrays;
import java.util.Locale;
import java.util.logging.Logger;

import javax.swing.SwingUtilities;

import com.fasterxml.jackson.databind.ObjectMapper;

import fr.tp.inf112.projects.canvas.controller.CanvasViewerController;
import fr.tp.inf112.projects.canvas.view.CanvasViewer;
import fr.tp.inf112.projects.canvas.view.FileCanvasChooser;
import fr.tp.inf112.projects.robotsim.json.FactoryObjectMapper;
import fr.tp.inf112.projects.robotsim.model.Factory;
import fr.tp.inf112.projects.robotsim.model.FactoryPersistenceManager;
import fr.tp.inf112.projects.robotsim.remote.FactoryPersistenceServer;
import fr.tp.inf112.projects.robotsim.remote.RemoteFactoryPersistenceManager;
import fr.tp.inf112.projects.robotsim.remote.RemoteFileCanvasChooser;

/**
 * Robotic factory simulator. The first argument is the mode: local (default), roundtrip, persistence,
 * distributed or events. Then come the host and port of the persistence server, and the host and port of
 * the simulation service.
 */
public class SimulatorApplication {

	private static final Logger LOGGER = Logger.getLogger(SimulatorApplication.class.getName());

	private static final String DEFAULT_SERVER_HOST = "localhost";

	public enum Mode {
		LOCAL, ROUNDTRIP, PERSISTENCE, DISTRIBUTED, EVENTS
	}

	public static void main(String[] args) {
		LOGGER.info("Starting the robot simulator...");
		
		LOGGER.config("With parameters " + Arrays.toString(args) + ".");
		
		final Mode mode = parseMode(args);
		
		// optional arguments: host and port of the persistence server, host and port of the simulation service
		final String serverHost = args.length > 1 ? args[1] : DEFAULT_SERVER_HOST;
		final int serverPort = parsePort(args, 2, FactoryPersistenceServer.DEFAULT_PORT);
		final String serviceHost = args.length > 3 ? args[3] : RemoteSimulatorController.DEFAULT_SERVICE_HOST;
		final int servicePort = parsePort(args, 4, RemoteSimulatorController.DEFAULT_SERVICE_PORT);
		
		LOGGER.config("Mode " + mode + ".");
		
		if (mode == Mode.PERSISTENCE || mode == Mode.DISTRIBUTED || mode == Mode.EVENTS) {
			LOGGER.config("The factory models are persisted on the server " + serverHost + ":" + serverPort + ".");
		}
		
		if (mode == Mode.DISTRIBUTED || mode == Mode.EVENTS) {
			LOGGER.config("The factory models are simulated by the service " + serviceHost + ":" + servicePort + ".");
		}
		
		final Factory factory = createFactory(mode);
		
		SwingUtilities.invokeLater(new Runnable() {
			  
			@Override
	        public void run() {
				switch (mode) {
					case LOCAL:
					case ROUNDTRIP: {
						// models in files of this computer, simulated by this program
						final FileCanvasChooser canvasChooser = new FileCanvasChooser("factory", "Puck Factory");
						final Component factoryViewer = new CanvasViewer(new SimulatorController(factory, new FactoryPersistenceManager(canvasChooser)));
						canvasChooser.setViewer(factoryViewer);
						
						break;
					}
					
					case PERSISTENCE: {
						final RemoteFileCanvasChooser canvasChooser = new RemoteFileCanvasChooser(serverHost, serverPort, FactoryPersistenceServer.FACTORY_FILE_EXTENSION, "Puck Factory");
						final CanvasViewerController controller = new SimulatorController(factory, new RemoteFactoryPersistenceManager(canvasChooser, serverHost, serverPort));
						final Component factoryViewer = new CanvasViewer(controller);
						canvasChooser.setViewer(factoryViewer);
						
						break;
					}
					
					case DISTRIBUTED:
					case EVENTS: {
						final RemoteFileCanvasChooser canvasChooser = new RemoteFileCanvasChooser(serverHost, serverPort, FactoryPersistenceServer.FACTORY_FILE_EXTENSION, "Puck Factory");
						final CanvasViewerController controller = new RemoteSimulatorController(factory, 
																								new RemoteFactoryPersistenceManager(canvasChooser, serverHost, serverPort),
																								serviceHost, 
																								servicePort,
																								mode == Mode.EVENTS);
						final Component factoryViewer = new CanvasViewer(controller);
						canvasChooser.setViewer(factoryViewer);
						
						break;
					}
				}
			}
		});
	}
	
	private static Factory createFactory(final Mode mode) {
		final Factory factory = SampleFactory.build();
		
		if (mode != Mode.ROUNDTRIP) {
			return factory;
		}
		
		try {
			final ObjectMapper objectMapper = FactoryObjectMapper.create();
			final String factoryAsJsonString = objectMapper.writeValueAsString(factory);
			LOGGER.fine("The factory serialized into JSON text: " + factoryAsJsonString);
			
			return objectMapper.readValue(factoryAsJsonString, Factory.class);
		}
		catch (final Exception ex) {
			throw new IllegalStateException("The factory could not be serialized into JSON text and read again.", ex);
		}
	}
	
	private static Mode parseMode(final String[] args) {
		if (args.length > 0) {
			try {
				return Mode.valueOf(args[0].trim().toUpperCase(Locale.ROOT));
			}
			catch (final IllegalArgumentException ex) {
				LOGGER.warning("Unknown mode '" + args[0] + "' (expected " + Arrays.toString(Mode.values()) + "). The mode " + Mode.LOCAL + " is used.");
			}
		}
		
		return Mode.LOCAL;
	}
	
	private static int parsePort(final String[] args,
								 final int argIndex,
								 final int defaultPort) {
		if (args.length > argIndex) {
			try {
				return Integer.parseInt(args[argIndex]);
			}
			catch (final NumberFormatException ex) {
				LOGGER.warning("Invalid port '" + args[argIndex] + "'. The default port " + defaultPort + " is used.");
			}
		}
		
		return defaultPort;
	}
}
