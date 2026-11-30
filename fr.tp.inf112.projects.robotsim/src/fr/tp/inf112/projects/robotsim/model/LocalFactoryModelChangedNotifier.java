package fr.tp.inf112.projects.robotsim.model;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import fr.tp.inf112.projects.canvas.controller.Observer;

/** Notifier used when the factory is simulated on the same computer as the viewer. */
public class LocalFactoryModelChangedNotifier implements FactoryModelChangedNotifier {

	// thread safe: the robot threads notify while the viewer can register
	private final List<Observer> observers = new CopyOnWriteArrayList<>();

	@Override
	public void notifyObservers() {
		for (final Observer observer : observers) {
			observer.modelChanged();
		}
	}

	@Override
	public boolean addObserver(final Observer observer) {
		return observers.add(observer);
	}

	@Override
	public boolean removeObserver(final Observer observer) {
		return observers.remove(observer);
	}
}
