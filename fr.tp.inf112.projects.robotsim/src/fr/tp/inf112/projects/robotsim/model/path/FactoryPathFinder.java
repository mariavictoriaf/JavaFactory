package fr.tp.inf112.projects.robotsim.model.path;

import java.util.List;

import fr.tp.inf112.projects.robotsim.model.Component;
import fr.tp.inf112.projects.robotsim.model.Factory;
import fr.tp.inf112.projects.robotsim.model.Position;

public interface FactoryPathFinder {

	// a path finder read from JSON has no factory, the robots give it before asking for a path
	void setFactoryModel(Factory factoryModel);


	List<Position> findPath(Component sourceComponent,
							Component targetComponent);
}
