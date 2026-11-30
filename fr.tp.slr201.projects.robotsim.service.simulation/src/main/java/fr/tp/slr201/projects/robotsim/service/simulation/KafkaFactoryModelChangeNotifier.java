package fr.tp.slr201.projects.robotsim.service.simulation;

import java.util.concurrent.CompletableFuture;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.kafka.support.SendResult;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;

import fr.tp.inf112.projects.canvas.controller.Observer;
import fr.tp.inf112.projects.robotsim.app.SimulationServiceUtils;
import fr.tp.inf112.projects.robotsim.model.Factory;
import fr.tp.inf112.projects.robotsim.model.FactoryModelChangedNotifier;

/**
 * Publishes the factory in a Kafka topic each time it changes.
 */
public class KafkaFactoryModelChangeNotifier implements FactoryModelChangedNotifier {

	private static final Logger LOGGER = Logger.getLogger(KafkaFactoryModelChangeNotifier.class.getName());

	private final Factory factoryModel;

	private final KafkaTemplate<String, Factory> simulationEventTemplate;

	// only the first error of a series is logged
	private volatile boolean failing;

	public KafkaFactoryModelChangeNotifier(final Factory factoryModel,
										   final KafkaTemplate<String, Factory> simulationEventTemplate) {
		this.factoryModel = factoryModel;
		this.simulationEventTemplate = simulationEventTemplate;

		// the broker creates the topic when the first event is sent
		TopicBuilder.name(SimulationServiceUtils.getTopicName(factoryModel)).build();
	}

	@Override
	public void notifyObservers() {
		try {
			final Message<Factory> factoryMessage = MessageBuilder.withPayload(factoryModel)
					.setHeader(KafkaHeaders.TOPIC, SimulationServiceUtils.getTopicName(factoryModel))
					.build();

			final CompletableFuture<SendResult<String, Factory>> sendResult = 
					simulationEventTemplate.send(factoryMessage);
			sendResult.whenComplete((result, ex) -> {
				if (ex != null) {
					logFailure(ex);
					throw new RuntimeException(ex);
				}

				failing = false;
			});
		}
		catch (final RuntimeException ex) {
			// a robot thread calls this method, Kafka must not stop it
			logFailure(ex);
		}
	}

	private void logFailure(final Throwable ex) {
		if (!failing) {
			failing = true;
			LOGGER.log(Level.WARNING, "The event could not be sent to Kafka.", ex);
		}
	}

	// the viewers read the events by themselves
	@Override
	public boolean addObserver(final Observer observer) {
		return false;
	}

	@Override
	public boolean removeObserver(final Observer observer) {
		return false;
	}
}
