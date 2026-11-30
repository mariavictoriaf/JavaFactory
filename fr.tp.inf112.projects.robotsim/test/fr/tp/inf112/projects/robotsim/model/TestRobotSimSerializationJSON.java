package fr.tp.inf112.projects.robotsim.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.util.List;
import java.util.logging.Logger;

import org.junit.Test;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import fr.tp.inf112.projects.robotsim.app.SampleFactory;
import fr.tp.inf112.projects.robotsim.json.FactoryObjectMapper;

/**
 * Tests the JSON serialization of the factory model with Jackson.
 */
public class TestRobotSimSerializationJSON {

	private static final Logger LOGGER = Logger.getLogger(TestRobotSimSerializationJSON.class.getName());

	private final ObjectMapper objectMapper;

	public TestRobotSimSerializationJSON() {
		// same mapper as the service and the viewer
		objectMapper = FactoryObjectMapper.create();
	}

	@Test
	public void testSerialization() throws IOException {
		final Factory factory = SampleFactory.build();

		final String factoryAsJsonString = objectMapper.writeValueAsString(factory);
		LOGGER.info(factoryAsJsonString);

		final Factory roundTrip = objectMapper.readValue(factoryAsJsonString, Factory.class);
		LOGGER.info(roundTrip.toString());

		assertNotNull(roundTrip);
		assertNotSame(factory, roundTrip);
		assertEquals(factory.toString(), roundTrip.toString());

		// writing the new factory must give the same text
		assertEquals(factoryAsJsonString, objectMapper.writeValueAsString(roundTrip));
	}

	public Factory getRoundTripFactory(final Factory factory) throws JsonProcessingException {
		final String factoryAsJsonString = objectMapper.writeValueAsString(factory);
		LOGGER.fine(factoryAsJsonString);

		return objectMapper.readValue(factoryAsJsonString, Factory.class);
	}

	@Test
	public void testComponentsKeepTheirType() throws IOException {
		final Factory factory = SampleFactory.build();
		final Factory roundTrip = getRoundTripFactory(factory);

		final List<Component> components = factory.getComponents();
		final List<Component> roundTripComponents = roundTrip.getComponents();
		assertEquals(components.size(), roundTripComponents.size());

		for (int index = 0; index < components.size(); index++) {
			final Component component = components.get(index);
			final Component copy = roundTripComponents.get(index);

			assertEquals(component.getClass(), copy.getClass());
			assertEquals(component.getName(), copy.getName());
			assertEquals(component.getxCoordinate(), copy.getxCoordinate());
			assertEquals(component.getyCoordinate(), copy.getyCoordinate());
			assertEquals(component.getWidth(), copy.getWidth());
			assertEquals(component.getHeight(), copy.getHeight());
			assertEquals(component.getPositionedShape().getClass(), copy.getPositionedShape().getClass());
		}
	}

	@Test
	public void testBidirectionalRelationshipIsRestored() throws IOException {
		final Factory roundTrip = getRoundTripFactory(SampleFactory.build());

		for (final Component component : roundTrip.getComponents()) {
						assertSame(roundTrip, component.getFactory());
		}
	}

	@Test
	public void testReferencesBetweenComponentsAreRestored() throws IOException {
		final Factory roundTrip = getRoundTripFactory(SampleFactory.build());

		int robotCount = 0;

		for (final Component component : roundTrip.getComponents()) {
			if (component instanceof Robot) {
				robotCount++;

				final Robot robot = (Robot) component;
				assertEquals(4, robot.getTargetComponents().size());

				// the targets are the same objects as the components of the factory
				for (final Component target : robot.getTargetComponents()) {
					assertTrue(roundTrip.getComponents().stream().anyMatch(candidate -> candidate == target));
				}
			}
			else if (component instanceof Room) {
				final Room room = (Room) component;

				for (final Door door : room.getDoors()) {
					assertSame(room, door.getRoom());
				}

				for (final Area area : room.getAreas()) {
					assertNotNull(area.getMachine());
					assertTrue(roundTrip.getComponents().stream().anyMatch(candidate -> candidate == area.getMachine()));
				}
			}
		}

		assertEquals(2, robotCount);
	}

	@Test
	public void testEmptyComponentsAreNullSafe() {
		// Jackson first creates the objects with the empty constructors
		final Component[] componentsWithoutShape = { new Area(), new Door(), new Machine(), new Conveyor(), 
													 new Puck(), new ChargingStation(), new Robot() };

		for (final Component component : componentsWithoutShape) {
			assertEquals(-1, component.getxCoordinate());
			assertEquals(-1, component.getyCoordinate());
			assertEquals(0, component.getWidth());
			assertEquals(0, component.getHeight());
			assertFalse(component.isSimulationStarted());
			assertNotNull(component.toString());
			component.notifyObservers();
		}

		final Component[] componentsWithDefaultShape = { new Factory(), new Room() };

		for (final Component component : componentsWithDefaultShape) {
			assertEquals(0, component.getxCoordinate());
			assertEquals(0, component.getWidth());
			assertFalse(component.isSimulationStarted());
			assertNotNull(component.toString());
		}
	}

	@Test
	public void testTransientAttributesAreHandled() throws IOException {
		final Factory factory = SampleFactory.build();
		factory.addObserver(() -> { });
		final String json = objectMapper.writeValueAsString(factory);

		assertFalse(json.contains("observers"));
		assertFalse(json.contains("figures"));
		assertFalse(json.contains("xCoordinate\" : -1"));
		assertFalse(json.contains("livelyLocked"));
		assertFalse(json.contains("mobile"));
		// the viewers need these two
		assertTrue(json.contains("\"simulationStarted\""));
		assertTrue(json.contains("\"blocked\""));
	}

	@Test
	public void testRoundTripFactoryCanBeSimulated() throws Exception {
		final Factory roundTrip = getRoundTripFactory(SampleFactory.build());
		final Robot robot1 = (Robot) findComponent(roundTrip, "Robot 1");
		final Robot robot2 = (Robot) findComponent(roundTrip, "Robot 2");
		final Position start1 = new Position(robot1.getxCoordinate(), robot1.getyCoordinate());
		final Position start2 = new Position(robot2.getxCoordinate(), robot2.getyCoordinate());

		roundTrip.startSimulation();
		assertTrue(roundTrip.isSimulationStarted());

		try {
			for (int step = 0; step < 30; step++) {
				Thread.sleep(50);
				assertFalse("Robots must not be at the same position", robot1.getPosition().equals(robot2.getPosition()));
			}
		}
		finally {
			roundTrip.stopSimulation();
		}

		assertFalse(roundTrip.isSimulationStarted());
		assertFalse("Robot 1 should have moved", start1.equals(robot1.getPosition()));
		assertFalse("Robot 2 should have moved", start2.equals(robot2.getPosition()));
	}

	@Test
	public void testSimulationStateIsSerialized() throws Exception {
		final Factory factory = SampleFactory.build();
		factory.startSimulation();

		try {
			final Factory roundTrip = getRoundTripFactory(factory);

			assertTrue(roundTrip.isSimulationStarted());
		}
		finally {
			factory.stopSimulation();
		}
	}

	@Test
	public void testSerializationWhileSimulating() throws Exception {
		final Factory factory = SampleFactory.build();
		factory.startSimulation();

		try {
			final long end = System.currentTimeMillis() + 1500;
			int count = 0;

			while (System.currentTimeMillis() < end) {
				final Factory roundTrip = getRoundTripFactory(factory);
				assertEquals(factory.getComponents().size(), roundTrip.getComponents().size());
				count++;
				Thread.sleep(5);
			}

			LOGGER.info(count + " models serialized and read while the simulation was running.");
			assertTrue(count > 10);
		}
		finally {
			factory.stopSimulation();
		}
	}

	@Test
	public void testJavaSerializationStillWorks() throws Exception {
		final Factory factory = SampleFactory.build();
		final java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();

		try (java.io.ObjectOutputStream output = new java.io.ObjectOutputStream(bytes)) {
			output.writeObject(factory);
		}

		try (java.io.ObjectInputStream input = new java.io.ObjectInputStream(new java.io.ByteArrayInputStream(bytes.toByteArray()))) {
			final Factory copy = (Factory) input.readObject();
			assertEquals(factory.toString(), copy.toString());
		}
	}

	private static Component findComponent(final Factory factory, final String name) {
		for (final Component component : factory.getComponents()) {
			if (name.equals(component.getName())) {
				return component;
			}
		}

		throw new AssertionError("No component named " + name);
	}
}
