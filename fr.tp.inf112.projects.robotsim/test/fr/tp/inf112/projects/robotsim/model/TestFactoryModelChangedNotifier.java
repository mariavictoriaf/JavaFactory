package fr.tp.inf112.projects.robotsim.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.Test;

import com.fasterxml.jackson.databind.ObjectMapper;

import fr.tp.inf112.projects.canvas.controller.Observer;
import fr.tp.inf112.projects.robotsim.app.SampleFactory;
import fr.tp.inf112.projects.robotsim.json.FactoryObjectMapper;

public class TestFactoryModelChangedNotifier {

	@Test
	public void testObserversAreNotified() {
		final Factory factory = SampleFactory.build();
		final AtomicInteger count = new AtomicInteger();
		final Observer observer = count::incrementAndGet;

		assertTrue(factory.addObserver(observer));
		factory.notifyObservers();
		factory.notifyObservers();
		assertEquals(2, count.get());

		assertTrue(factory.removeObserver(observer));
		factory.notifyObservers();
		assertEquals(2, count.get());
	}

	@Test
	public void testFactoryUsesTheNotifierItIsGiven() {
		final Factory factory = SampleFactory.build();
		final AtomicInteger count = new AtomicInteger();

		factory.setNotifier(new FactoryModelChangedNotifier() {

			@Override
			public void notifyObservers() {
				count.incrementAndGet();
			}

			@Override
			public boolean addObserver(final Observer observer) {
				return false;
			}

			@Override
			public boolean removeObserver(final Observer observer) {
				return false;
			}
		});

		factory.notifyObservers();
		assertEquals(1, count.get());
		assertFalse(factory.addObserver(() -> { }));
	}

	@Test
	public void testChangeOfTheModelNotifiesTheObservers() {
		final Factory factory = new Factory(100, 100, "Test", 5);
		final AtomicInteger count = new AtomicInteger();
		factory.addObserver(count::incrementAndGet);

		factory.startSimulation();
		factory.stopSimulation();

		assertEquals(2, count.get());
	}

	@Test
	public void testNotifierIsNotWrittenInJson() throws Exception {
		final ObjectMapper objectMapper = FactoryObjectMapper.create();
		final Factory factory = SampleFactory.build();
		factory.addObserver(() -> { });

		final String json = objectMapper.writeValueAsString(factory);
		assertFalse(json.contains("notifier"));
		assertFalse(json.contains("observers"));

		final Factory copy = objectMapper.readValue(json, Factory.class);
		assertNotNull(copy.getNotifier());
		assertTrue(copy.addObserver(() -> { }));
	}

	@Test
	public void testNotifierExistsAfterJavaDeserialization() throws Exception {
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();

		try (ObjectOutputStream output = new ObjectOutputStream(bytes)) {
			output.writeObject(SampleFactory.build());
		}

		try (ObjectInputStream input = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
			final Factory copy = (Factory) input.readObject();
			final AtomicInteger count = new AtomicInteger();

			assertTrue(copy.addObserver(count::incrementAndGet));
			copy.notifyObservers();
			assertEquals(1, count.get());
		}
	}
}
