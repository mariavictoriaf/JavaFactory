package fr.tp.inf112.projects.robotsim.app;

import java.awt.GraphicsEnvironment;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.logging.Level;
import java.util.logging.Logger;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import fr.tp.inf112.projects.canvas.controller.Observer;
import fr.tp.inf112.projects.canvas.model.Canvas;
import fr.tp.inf112.projects.canvas.model.CanvasPersistenceManager;
import fr.tp.inf112.projects.robotsim.json.FactoryObjectMapper;
import fr.tp.inf112.projects.robotsim.model.Factory;
import fr.tp.inf112.projects.robotsim.model.LocalFactoryModelChangedNotifier;

/**
 * Controller that lets the simulation service simulate the factory and shows a copy of its model.
 * The copy is refreshed by polling the service or by reading the Kafka events.
 */
public class RemoteSimulatorController extends SimulatorController {

	private static final Logger LOGGER = Logger.getLogger(RemoteSimulatorController.class.getName());

	public static final String DEFAULT_SERVICE_HOST = "localhost";

	public static final int DEFAULT_SERVICE_PORT = 8080;

	// time between two requests for the model (ms)
	private static final long REFRESH_PERIOD = 100;

	// number of failed requests in a row before giving up
	private static final int MAX_CONSECUTIVE_FAILURES = 5;

	private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(10);

	private final String serviceHost;

	private final int servicePort;

	private final HttpClient httpClient;

	private final ObjectMapper objectMapper;

	private final LocalFactoryModelChangedNotifier notifier;

	private final boolean eventDriven;

	// thread of the updater (polling) or of the Kafka consumer
	private volatile Thread updaterThread;

	private volatile FactorySimulationEventConsumer eventConsumer;

	public RemoteSimulatorController(final Factory factoryModel,
									 final CanvasPersistenceManager persistenceManager,
									 final String serviceHost,
									 final int servicePort) {
		this(factoryModel, persistenceManager, serviceHost, servicePort, true);
	}

	public RemoteSimulatorController(final Factory factoryModel,
									 final CanvasPersistenceManager persistenceManager,
									 final String serviceHost,
									 final int servicePort,
									 final boolean eventDriven) {
		super(factoryModel, persistenceManager);

		this.serviceHost = serviceHost;
		this.servicePort = servicePort;
		this.eventDriven = eventDriven;
		this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
		// same mapper as the service
		this.objectMapper = FactoryObjectMapper.create();
		this.notifier = new LocalFactoryModelChangedNotifier();

		if (factoryModel != null) {
			factoryModel.setNotifier(notifier);
		}
	}

	@Override
	public boolean addObserver(final Observer observer) {
		return notifier.addObserver(observer);
	}

	@Override
	public boolean removeObserver(final Observer observer) {
		return notifier.removeObserver(observer);
	}

	@Override
	public void startAnimation() {
		final String factoryId = getFactoryId();
		
		LOGGER.info("Asking the simulation service " + serviceHost + ":" + servicePort + " to simulate '" + factoryId + "'.");

		final boolean started = callBooleanService("start", factoryId);

		if (!started) {
			throw new IllegalStateException("The simulation service could not start the simulation of '" + factoryId 
											+ "'. Is the model saved on the persistence server?");
		}

		try {
			final Factory remoteFactoryModel = getFactory();

			if (remoteFactoryModel == null) {
				throw new IllegalStateException("The simulation service does not simulate '" + factoryId + "'.");
			}

			setCanvas(remoteFactoryModel);
		}
		catch (final IOException ex) {
			throw new IllegalStateException("The model simulated by the service could not be read.", ex);
		}

		if (eventDriven) {
			startEventConsumer();
		}
		else {
			startUpdater();
		}
	}

	@Override
	public void stopAnimation() {
		final String factoryId = getFactoryId();

		LOGGER.info("Asking the simulation service " + serviceHost + ":" + servicePort + " to stop simulating '" + factoryId + "'.");

		final boolean stopped = callBooleanService("stop", factoryId);

		if (!stopped) {
			LOGGER.warning("The simulation service was not simulating '" + factoryId + "'.");
		}

		// the viewer must know that the simulation is stopped
		stopRefreshing();
		getCanvas().stopSimulation();
	}

	@Override
	public void setCanvas(final Canvas canvasModel) {
		final Factory factory = (Factory) canvasModel;

		if (factory != null) {
			// the views are registered in the notifier of the controller
			factory.setNotifier(notifier);
		}

		super.setCanvas(canvasModel);
		notifier.notifyObservers();
	}

	public void setCanvas(final String canvasAsJson) {
		try {
			setCanvas(objectMapper.readValue(canvasAsJson, Factory.class));
		}
		catch (final JsonProcessingException ex) {
			LOGGER.log(Level.WARNING, "The JSON text received is not a factory.", ex);
		}
	}

	/** Gets the model simulated by the service, null if it does not simulate it. */
	protected Factory getFactory() 
	throws IOException {
		final HttpResponse<String> response = sendGetRequest("/simulation/" + getFactoryId());
		
		if (response.statusCode() == 404) {
			return null;
		}
		
		checkStatus(response);
		
		return objectMapper.readValue(response.body(), Factory.class);
	}

	private void startUpdater() {
		stopRefreshing();

		final Thread thread = new Thread(this::runUpdater, "Thread-RemoteFactoryUpdater");
		thread.setDaemon(true);
		updaterThread = thread;
		thread.start();
	}

	private void startEventConsumer() {
		stopRefreshing();

		final FactorySimulationEventConsumer consumer = new FactorySimulationEventConsumer(this);
		final Thread thread = new Thread(() -> runEventConsumer(consumer), "Thread-FactorySimulationEventConsumer");
		thread.setDaemon(true);
		eventConsumer = consumer;
		updaterThread = thread;
		thread.start();
	}

	private void runEventConsumer(final FactorySimulationEventConsumer consumer) {
		try {
			consumer.consumeMessages();
		}
		catch (final RuntimeException ex) {
			// stopped on purpose
			if (updaterThread == Thread.currentThread()) {
				LOGGER.log(Level.SEVERE, "The simulation events could not be read.", ex);
				stopAfterFailure(ex);
			}
		}
	}

	private void stopRefreshing() {
		final Thread thread = updaterThread;
		final FactorySimulationEventConsumer consumer = eventConsumer;
		updaterThread = null;
		eventConsumer = null;
		
		if (consumer != null) {
			consumer.stop();
		}
		else if (thread != null && thread != Thread.currentThread()) {
			thread.interrupt();
		}
		
		if (thread != null && thread != Thread.currentThread()) {
			try {
				// wait for the thread, it must not set the model after the stop
				thread.join(1000);
			}
			catch (final InterruptedException ex) {
				Thread.currentThread().interrupt();
			}
		}
	}

	private void runUpdater() {
		int failures = 0;
		
		try {
			while (updaterThread == Thread.currentThread() && isAnimationRunning()) {
				try {
					updateViewer();
					failures = 0;
				}
				catch (final IOException | IllegalStateException ex) {
					if (updaterThread != Thread.currentThread()) {
						// stopped during the request, not an error
						return;
					}
					
					failures++;
					LOGGER.warning("Could not refresh the factory model (" + failures + "/" + MAX_CONSECUTIVE_FAILURES + "): " + ex);
					LOGGER.log(Level.FINE, "Details of the problem.", ex);

					if (failures >= MAX_CONSECUTIVE_FAILURES) {
						LOGGER.severe("The simulation service does not answer any more: the animation is stopped.");
						stopAfterFailure(ex);

						return;
					}
				}

				Thread.sleep(REFRESH_PERIOD);
			}
		}
		catch (final InterruptedException ex) {
			// stopped from the viewer
			Thread.currentThread().interrupt();
		}
	}

	private void updateViewer()
	throws IOException {
		final Factory remoteFactoryModel = getFactory();
		
		if (remoteFactoryModel == null) {
			// not simulated any more (stopped by someone else?)
			LOGGER.info("The simulation service no longer simulates '" + getFactoryId() + "'.");
			getCanvas().stopSimulation();
			
			return;
		}
		
		if (updaterThread == Thread.currentThread()) {
			setCanvas(remoteFactoryModel);
		}
	}

	private void stopAfterFailure(final Exception cause) {
		updaterThread = null;
		getCanvas().stopSimulation();

		if (!GraphicsEnvironment.isHeadless()) {
			SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(null, 
					"The connection to the simulation service was lost (" + cause.getMessage() + ").\nThe animation was stopped.", 
					"Error", 
					JOptionPane.ERROR_MESSAGE));
		}
	}

	private String getFactoryId() {
		final Factory factory = getCanvas();
		final String factoryId = factory == null ? null : factory.getId();

		if (factoryId == null) {
			throw new IllegalStateException("The model has no identifier: save it first (File > Save Canvas) "
										  + "so that the simulation service can read it from the persistence server.");
		}

		return factoryId;
	}

	private boolean callBooleanService(final String operation,
									   final String factoryId) {
		try {
			final HttpResponse<String> response = sendGetRequest("/simulation/" + operation + "/" + factoryId);
			checkStatus(response);

			return objectMapper.readValue(response.body(), Boolean.class);
		}
		catch (final IOException ex) {
			throw new IllegalStateException("The simulation service " + serviceHost + ":" + servicePort 
											+ " could not be called: " + ex.getMessage(), ex);
		}
	}

	private HttpResponse<String> sendGetRequest(final String path)
	throws IOException {
		try {
			// the URI constructor encodes the special characters
			final URI uri = new URI("http", null, serviceHost, servicePort, path, null, null);
			final HttpRequest request = HttpRequest.newBuilder().uri(uri).timeout(REQUEST_TIMEOUT).GET().build();
			
			LOGGER.fine(() -> "GET " + uri);
			
			return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
		}
		catch (final URISyntaxException ex) {
			throw new IOException("Invalid request path '" + path + "'.", ex);
		}
		catch (final InterruptedException ex) {
			Thread.currentThread().interrupt();
			
			throw new IOException("The request was interrupted.", ex);
		}
	}

	private static void checkStatus(final HttpResponse<String> response)
	throws IOException {
		if (response.statusCode() != 200) {
			throw new IOException("The simulation service answered with the HTTP status " + response.statusCode() + ".");
		}
	}
}
