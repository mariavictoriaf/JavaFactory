package fr.tp.slr201.projects.robotsim.service.simulation;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

import fr.tp.inf112.projects.canvas.model.Canvas;
import fr.tp.inf112.projects.robotsim.model.Factory;
import fr.tp.inf112.projects.robotsim.model.FactoryModelChangedNotifier;
import fr.tp.inf112.projects.robotsim.remote.RemoteFactoryPersistenceManager;
import jakarta.annotation.PreDestroy;

@Service
public class SimulationService {

	private static final Logger LOGGER = Logger.getLogger(SimulationService.class.getName());

	// the simulated models, by id (name of the file on the persistence server)
	private final Map<String, Factory> simulatedFactories = new ConcurrentHashMap<>();

	private final RemoteFactoryPersistenceManager persistenceManager;

	private final KafkaTemplate<String, Factory> simulationEventTemplate;

	public SimulationService(@Value("${simulation.persistence.host:localhost}") final String persistenceHost,
							 @Value("${simulation.persistence.port:8889}") final int persistencePort,
							 final KafkaTemplate<String, Factory> simulationEventTemplate) {
		this.simulationEventTemplate = simulationEventTemplate;
		// no canvas chooser: the service only reads the models
		this.persistenceManager = new RemoteFactoryPersistenceManager(null, persistenceHost, persistencePort);

		LOGGER.info("The factory models are read from the persistence server " + persistenceHost + ":" + persistencePort + ".");
	}

	public synchronized boolean startSimulation(final String factoryId) {
		if (factoryId == null || factoryId.isBlank()) {
			LOGGER.warning("Cannot simulate a factory without identifier.");

			return false;
		}

		final Factory simulatedFactory = simulatedFactories.get(factoryId);

		if (simulatedFactory != null && simulatedFactory.isSimulationStarted()) {
			LOGGER.info("The factory '" + factoryId + "' is already being simulated.");

			return true;
		}

		try {
			final Canvas canvas = persistenceManager.read(factoryId);

			if (!(canvas instanceof Factory)) {
				LOGGER.severe("'" + factoryId + "' is not a factory model.");

				return false;
			}

			final Factory factory = (Factory) canvas;
			// the viewer asks for the model with its id
			factory.setId(factoryId);
			
			// each change of the model is published in the Kafka topic of the factory
			final FactoryModelChangedNotifier notifier = new KafkaFactoryModelChangeNotifier(factory, simulationEventTemplate);
			factory.setNotifier(notifier);
			
			simulatedFactories.put(factoryId, factory);
			factory.startSimulation();

			LOGGER.info("Started the simulation of the factory '" + factoryId + "' (" + factory.getName() + "). " 
						+ simulatedFactories.size() + " factory model(s) being simulated.");

			return true;
		}
		catch (final IOException | RuntimeException ex) {
			LOGGER.log(Level.SEVERE, "The simulation of the factory '" + factoryId + "' could not be started.", ex);

			return false;
		}
	}

	public Factory getSimulatedFactory(final String factoryId) {
		return factoryId == null ? null : simulatedFactories.get(factoryId);
	}

	public synchronized boolean stopSimulation(final String factoryId) {
		final Factory factory = factoryId == null ? null : simulatedFactories.remove(factoryId);

		if (factory == null) {
			LOGGER.warning("The factory '" + factoryId + "' is not being simulated.");

			return false;
		}

		factory.stopSimulation();

		LOGGER.info("Stopped the simulation of the factory '" + factoryId + "'. " 
					+ simulatedFactories.size() + " factory model(s) being simulated.");

		return true;
	}

	public List<String> getSimulatedFactoryIds() {
		return new ArrayList<>(simulatedFactories.keySet());
	}

	@PreDestroy
	public synchronized void stopAllSimulations() {
		for (final Factory factory : simulatedFactories.values()) {
			factory.stopSimulation();
		}

		simulatedFactories.clear();
	}
}
