package fr.tp.inf112.projects.robotsim.model;

import com.fasterxml.jackson.annotation.JsonIgnore;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import fr.tp.inf112.projects.canvas.model.Style;
import fr.tp.inf112.projects.canvas.model.impl.RGBColor;
import fr.tp.inf112.projects.robotsim.model.motion.Motion;
import fr.tp.inf112.projects.robotsim.model.path.FactoryPathFinder;
import fr.tp.inf112.projects.robotsim.model.shapes.CircularShape;
import fr.tp.inf112.projects.robotsim.model.shapes.PositionedShape;
import fr.tp.inf112.projects.robotsim.model.shapes.RectangularShape;

public class Robot extends Component {
	
	private static final long serialVersionUID = -1218857231970296747L;

	private static final Style STYLE = new ComponentStyle(RGBColor.GREEN, RGBColor.BLACK, 3.0f, null);

	private static final Style BLOCKED_STYLE = new ComponentStyle(RGBColor.RED, RGBColor.BLACK, 3.0f, new float[]{4.0f});

	private final Battery battery;
	
	private int speed;
	
	private List<Component> targetComponents;
	
	private transient Iterator<Component> targetComponentsIterator;
	
	private Component currTargetComponent;
	
	private transient Iterator<Position> currentPathPositionsIter;
	
	// volatile: read by the GUI thread
	private transient volatile boolean blocked;

	// volatile: read by the other robots
	private volatile Position blockedTargetPosition;
	
	private FactoryPathFinder pathFinder;

	// for Jackson
	public Robot() {
		this(null, null, null, null, null);
	}

	public Robot(final Factory factory,
				 final FactoryPathFinder pathFinder,
				 final CircularShape shape,
				 final Battery battery,
				 final String name ) {
		super(factory, shape, name);
		
		this.pathFinder = pathFinder;
		
		this.battery = battery;
		
		targetComponents = new ArrayList<>();
		currTargetComponent = null;
		currentPathPositionsIter = null;
		speed = 5;
		setBlocked(false);
		blockedTargetPosition = null;
	}

	@Override
	public String toString() {
		return super.toString() + " battery=" + battery + "]";
	}

	public Battery getBattery() {
		return battery;
	}

	public int getSpeed() {
		return speed;
	}

	public void setSpeed(final int speed) {
		this.speed = speed;
	}
	
	// runtime state, not serialized
	@JsonIgnore
	public Position getBlockedTargetPosition() {
		return blockedTargetPosition;
	}
	
	public List<Component> getTargetComponents() {
		if (targetComponents == null) {
			targetComponents = new ArrayList<>();
		}
		
		return targetComponents;
	}
	
	public boolean addTargetComponent(final Component targetComponent) {
		return getTargetComponents().add(targetComponent);
	}
	
	public boolean removeTargetComponent(final Component targetComponent) {
		return getTargetComponents().remove(targetComponent);
	}
	
	@JsonIgnore
	@Override
	public boolean isMobile() {
		return true;
	}
	
	// serialized so that the viewer can show the blocked robots
	public boolean isBlocked() {
		return blocked;
	}

	public FactoryPathFinder getPathFinder() {
		return pathFinder;
	}

	public void setPathFinder(final FactoryPathFinder pathFinder) {
		this.pathFinder = pathFinder;
	}

	public void setBlocked(boolean blocked) {
		if ( this.blocked != blocked) {
			this.blocked = blocked;
			notifyObservers();
		}
	}

	@Override
	public boolean behave() {
		if (getTargetComponents().isEmpty()) {
			return false;
		}
		
		if (currTargetComponent == null || hasReachedCurrentTarget()) {
			currTargetComponent = nextTargetComponentToVisit();
			
			computePathToCurrentTargetComponent();
		} else if (currentPathPositionsIter == null) {
			// the path is transient, so a deserialized robot has a target but no path
			computePathToCurrentTargetComponent();
		}

		return moveToNextPathPosition() != 0;
	}
		
	private Component nextTargetComponentToVisit() {
		if (targetComponentsIterator == null || !targetComponentsIterator.hasNext()) {
			targetComponentsIterator = getTargetComponents().iterator();
		}
		
		return targetComponentsIterator.hasNext() ? targetComponentsIterator.next() : null;
	}
	
	private int moveToNextPathPosition() {
		final Position targetPosition = getTargetPosition();
		
		if (targetPosition == null) {
			// There is no free path to the target
			setBlocked(true);
			
			return 0;
		}
		
		// one robot at a time on the target position
		final SynchronizedPosition lockedPosition = getFactory().getSynchronizedPosition(targetPosition);
		int displacement = 0;
		
		lockedPosition.lock();
		
		try {
			final Motion motion = computeMotion(targetPosition);
			
			displacement = motion == null ? 0 : motion.moveToTarget();
		}
		finally {
			// always unlock
			lockedPosition.unlock();
		}
		
		if (displacement != 0) {
			notifyObservers();
		}
		else if (isLivelyLocked()) {
			final Position freeNeighbouringPosition = findFreeNeighbouringPosition();
			
			if (freeNeighbouringPosition != null) {
				// step aside to let the other robot pass
				blockedTargetPosition = freeNeighbouringPosition;
				displacement = moveToNextPathPosition();
				computePathToCurrentTargetComponent();
			}
		}
		
		return displacement;
	}
	
	// both robots wait for the position of the other one
	@JsonIgnore
	public boolean isLivelyLocked() {
		final Position blockedPosition = getBlockedTargetPosition();
		
		if (blockedPosition == null) {
			return false;
		}
		
		final Component otherComponent = getFactory().getMobileComponentAt(blockedPosition, this);
		
		return otherComponent instanceof Robot &&
			   getPosition().equals(((Robot) otherComponent).getBlockedTargetPosition());
	}
	
	// free position next to the robot: right first, then left, then back
	private Position findFreeNeighbouringPosition() {
		final Position blockedPosition = getBlockedTargetPosition();
		
		if (blockedPosition == null) {
			return null;
		}
		
		final int resolution = getFactory().getPathResolution();
		
		// direction of the blocked move (-1, 0 or 1)
		final int xDirection = Integer.signum(blockedPosition.getxCoordinate() - getxCoordinate());
		final int yDirection = Integer.signum(blockedPosition.getyCoordinate() - getyCoordinate());
		
		// right, left, back (the y axis points down)
		final int[][] steps = { {-yDirection, xDirection}, {yDirection, -xDirection}, {-xDirection, -yDirection} };
		
		for (final int[] step : steps) {
			if (step[0] == 0 && step[1] == 0) {
				continue;
			}
			
			final int xCoordinate = getxCoordinate() + step[0] * resolution;
			final int yCoordinate = getyCoordinate() + step[1] * resolution;
			
			if (isFreePosition(xCoordinate, yCoordinate, resolution)) {
				return new Position(xCoordinate, yCoordinate);
			}
		}
		
		return null;
	}
	
	private boolean isFreePosition(final int xCoordinate,
								   final int yCoordinate,
								   final int resolution) {
		final Factory factory = getFactory();
		
		// inside the factory
		if (xCoordinate < 0 || yCoordinate < 0 || 
			xCoordinate + resolution > factory.getWidth() || yCoordinate + resolution > factory.getHeight()) {
			return false;
		}
		
		// no obstacle
		final PositionedShape cell = new RectangularShape(xCoordinate, yCoordinate, resolution, resolution);
		
		// no other robot
		final PositionedShape robotShape = new RectangularShape(xCoordinate, yCoordinate, 2, 2);
		
		return !factory.hasObstacleAt(cell) && !factory.hasMobileComponentAt(robotShape, this);
	}
	
	private void computePathToCurrentTargetComponent() {
		// a path finder read from JSON has no factory
		pathFinder.setFactoryModel(getFactory());
		
		final List<Position> currentPathPositions = pathFinder.findPath(this, currTargetComponent);
		currentPathPositionsIter = currentPathPositions.iterator();
	}
	
	// the target position must be locked by the caller
	private Motion computeMotion(final Position targetPosition) {
		final PositionedShape shape = new RectangularShape(targetPosition.getxCoordinate(),
														   targetPosition.getyCoordinate(),
				   										   2,
				   										   2);
		
		// If there is another robot, memorize the blocked target position for the next run
		if (getFactory().hasMobileComponentAt(shape, this)) {
			this.blockedTargetPosition = targetPosition;
			
			return null;
		}

		// Reset the memorized position
		this.blockedTargetPosition = null;
			
		return new Motion(getPosition(), targetPosition);
	}
	
	private Position getTargetPosition() {
		// If a target position was memorized, it means that the robot was blocked during the last iteration 
		// so it waited for another robot to pass. So try to move to this memorized position otherwise move to  
		// next position of the path, null if there is none
		if (this.blockedTargetPosition != null) {
			return this.blockedTargetPosition;
		}
		
		return currentPathPositionsIter.hasNext() ? currentPathPositionsIter.next() : null;
	}
	
	private boolean hasReachedCurrentTarget() {
		return getPositionedShape().overlays(currTargetComponent.getPositionedShape());
	}
	
	@Override
	public boolean canBeOverlayed(final PositionedShape shape) {
		return true;
	}
	
	@JsonIgnore
	@Override
	public Style getStyle() {
		return isBlocked() ? BLOCKED_STYLE : STYLE;
	}
}
