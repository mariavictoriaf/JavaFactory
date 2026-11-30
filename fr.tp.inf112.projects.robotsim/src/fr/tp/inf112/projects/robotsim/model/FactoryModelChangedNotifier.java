package fr.tp.inf112.projects.robotsim.model;

import fr.tp.inf112.projects.canvas.controller.Observer;

/** Notifies the observers of a factory model when it has changed. */
public interface FactoryModelChangedNotifier {

	void notifyObservers();

	boolean addObserver(Observer observer);

	boolean removeObserver(Observer observer);
}
