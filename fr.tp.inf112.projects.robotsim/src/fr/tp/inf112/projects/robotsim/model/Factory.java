package fr.tp.inf112.projects.robotsim.model;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

import com.fasterxml.jackson.annotation.JsonGetter;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonManagedReference;
import com.fasterxml.jackson.annotation.JsonSetter;

import fr.tp.inf112.projects.canvas.controller.Observable;
import fr.tp.inf112.projects.canvas.controller.Observer;
import fr.tp.inf112.projects.canvas.model.Canvas;
import fr.tp.inf112.projects.canvas.model.Figure;
import fr.tp.inf112.projects.canvas.model.Style;
import fr.tp.inf112.projects.robotsim.model.shapes.PositionedShape;
import fr.tp.inf112.projects.robotsim.model.shapes.RectangularShape;

public class Factory extends Component implements Canvas, Observable {

	private static final long serialVersionUID = 5156526483612458192L;
	
	private static final ComponentStyle DEFAULT = new ComponentStyle(5.0f);

	@JsonManagedReference
    private final List<Component> components;

	// not part of the model
	@JsonIgnore
	private transient volatile FactoryModelChangedNotifier notifier;

	// volatile: read by the threads of the components
	private transient volatile boolean simulationStarted;

	// one lock per position of the grid, not saved
	private transient ConcurrentMap<Long, SynchronizedPosition> synchronizedPositions;
	
	private int pathResolution;

	// for Jackson
	public Factory() {
		this(0, 0, null, 0);
	}

	public Factory(final int width,
				   final int height,
				   final String name,
				   final int pathResolution) {
		super(null, new RectangularShape(0, 0, width, height), name);
		
		this.pathResolution = pathResolution;
		components = new ArrayList<>();
		notifier = new LocalFactoryModelChangedNotifier();
		simulationStarted = false;
	}
	
	// the constructor is not called when deserializing
	private void readObject(final ObjectInputStream in)
	throws IOException, ClassNotFoundException {
		in.defaultReadObject();
		notifier = new LocalFactoryModelChangedNotifier();
	}

	@JsonIgnore
	public FactoryModelChangedNotifier getNotifier() {
		return notifier;
	}

	@JsonIgnore
	public void setNotifier(final FactoryModelChangedNotifier notifier) {
		this.notifier = notifier;
	}

	@Override
	public boolean addObserver(Observer observer) {
		if (notifier == null) {
			return false;
		}

		return notifier.addObserver(observer);
	}

	@Override
	public boolean removeObserver(Observer observer) {
		if (notifier == null) {
			return false;
		}

		return notifier.removeObserver(observer);
	}

	@Override
	public void notifyObservers() {
		if (notifier != null) {
			notifier.notifyObservers();
		}
	}

	public boolean addComponent(final Component component) {
		if (components.add(component)) {
			notifyObservers();
			
			return true;
		}
		
		return false;
	}

	public boolean removeComponent(final Component component) {
		if (components.remove(component)) {
			notifyObservers();
			
			return true;
		}
		
		return false;
	}

	public List<Component> getComponents() {
		return components;
	}

	// computed from the components
	@JsonIgnore
	@SuppressWarnings({ "unchecked", "rawtypes" })
	@Override
	public Collection<Figure> getFigures() {
		return (Collection) components;
	}
	
	public int getPathResolution() {
		return pathResolution;
	}

	public void setPathResolution(int pathResolution) {
		this.pathResolution = pathResolution;
	}

	@Override
	public String toString() {
		return super.toString() + " components=" + components + "]";
	}
	
	// transient, but the viewer needs it so it is serialized with its own getter and setter
	@JsonGetter("simulationStarted")
	public boolean getSimulationStartedState() {
		return simulationStarted;
	}

	@JsonSetter("simulationStarted")
	public void setSimulationStartedState(final boolean simulationStarted) {
		this.simulationStarted = simulationStarted;
	}

	@JsonIgnore
	@Override
	public boolean isSimulationStarted() {
		return simulationStarted;
	}

	public void startSimulation() {
		if (!isSimulationStarted()) {
			this.simulationStarted = true;
			notifyObservers();

			// one thread per component
			behave();
		}
	}

	public void stopSimulation() {
		if (isSimulationStarted()) {
			this.simulationStarted = false;
			
			notifyObservers();
		}
	}

	@Override
	public boolean behave() {
		boolean behaved = false;
		
		for (final Component component : getComponents()) {
			final Thread componentThread = new Thread(component, "Thread-" + component.getName());
			componentThread.start();
			
			behaved = true;
		}
		
		return behaved;
	}
	
	@JsonIgnore
	@Override
	public Style getStyle() {
		return DEFAULT;
	}
	
	public boolean hasObstacleAt(final PositionedShape shape) {
		for (final Component component : getComponents()) {
			if (component.overlays(shape) && !component.canBeOverlayed(shape)) {
				return true;
			}
		}
		
		return false;
	}
	
	public boolean hasMobileComponentAt(final PositionedShape shape,
										final Component movingComponent) {
		for (final Component component : getComponents()) {
			if (component != movingComponent && component.isMobile() && component.overlays(shape)) {
				return true;
			}
		}
		
		return false;
	}
	
	public Component getMobileComponentAt(	final Position position,
											final Component ignoredComponent) {
		if (position == null) {
			return null;
		}
		
		return getMobileComponentAt(new RectangularShape(position.getxCoordinate(), position.getyCoordinate(), 2, 2), ignoredComponent);
	}
	
	public Component getMobileComponentAt(	final PositionedShape shape,
											final Component ignoredComponent) {
		if (shape == null) {
			return null;
		}
		
		for (final Component component : getComponents()) {
			if (component != ignoredComponent && component.isMobile() && component.overlays(shape)) {
				return component;
			}
		}
		
		return null;
	}

	private synchronized ConcurrentMap<Long, SynchronizedPosition> getSynchronizedPositions() {
		// created when needed, the field is transient
		if (synchronizedPositions == null) {
			synchronizedPositions = new ConcurrentHashMap<>();
		}
		
		return synchronizedPositions;
	}
	
	/** One lock per cell of the path grid. */
	public SynchronizedPosition getSynchronizedPosition(final Position position) {
		final int resolution = getPathResolution();
		final int xIndex = Math.floorDiv(position.getxCoordinate(), resolution);
		final int yIndex = Math.floorDiv(position.getyCoordinate(), resolution);
		
		// both indexes in one key
		final long key = ((long) xIndex << 32) | (yIndex & 0xFFFFFFFFL);
		
		return getSynchronizedPositions().computeIfAbsent(key, 
				cellKey -> new SynchronizedPosition(xIndex * resolution, yIndex * resolution));
	}
}
