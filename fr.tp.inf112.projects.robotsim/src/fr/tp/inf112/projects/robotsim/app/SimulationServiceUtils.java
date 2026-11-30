package fr.tp.inf112.projects.robotsim.app;

import java.util.Properties;
import java.util.UUID;

import org.apache.kafka.clients.consumer.ConsumerConfig;

import fr.tp.inf112.projects.robotsim.model.Factory;

/** Kafka settings shared by the simulation service and the viewer. */
public class SimulationServiceUtils {

	public static final String BOOTSTRAP_SERVERS = "localhost:9092";

	private static final String GROUP_ID = "Factory-Simulation-Group";

	// only new events, the viewer starts with the current state of the factory
	private static final String AUTO_OFFSET_RESET = "latest";

	private static final String TOPIC = "simulation-";

	public static String getTopicName(final Factory factoryModel) {
		return TOPIC + factoryModel.getId();
	}

	public static Properties getDefaultConsumerProperties() {
		final Properties props = new Properties();
		props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, BOOTSTRAP_SERVERS);
		// one group per viewer, so that each viewer gets all the events
		props.put(ConsumerConfig.GROUP_ID_CONFIG, GROUP_ID + "-" + UUID.randomUUID());
		props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, AUTO_OFFSET_RESET);
		props.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, "false");

		return props;
	}
}
