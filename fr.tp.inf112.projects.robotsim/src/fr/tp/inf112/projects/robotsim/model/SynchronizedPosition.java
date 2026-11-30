package fr.tp.inf112.projects.robotsim.model;

import java.util.concurrent.locks.ReentrantLock;

/** A position of the grid that can be locked. */
public class SynchronizedPosition extends Position {

	private static final long serialVersionUID = 4821938472910374651L;

	private final ReentrantLock lock;

	// for Jackson
	public SynchronizedPosition() {
		this(0, 0);
	}

	public SynchronizedPosition(final int xCoordinate,
								final int yCoordinate) {
		super(xCoordinate, yCoordinate);

		lock = new ReentrantLock();
	}

	public void lock() {
		lock.lock();
	}

	public void unlock() {
		lock.unlock();
	}
}
