package fr.tp.slr201.projects.robotsim.service.simulation;

import java.util.List;
import java.util.logging.Logger;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import fr.tp.inf112.projects.robotsim.model.Factory;

@RestController
public class SimulationController {

	private static final Logger LOGGER = Logger.getLogger(SimulationController.class.getName());

	private final SimulationService simulationService;

	public SimulationController(final SimulationService simulationService) {
		this.simulationService = simulationService;
	}

	@GetMapping("/simulation/start/{factoryId}")
	public boolean startSimulation(@PathVariable("factoryId") final String factoryId) {
		LOGGER.info("Request: start the simulation of '" + factoryId + "'.");

		return simulationService.startSimulation(factoryId);
	}

	@GetMapping("/simulation/{factoryId}")
	public ResponseEntity<Factory> retrieveSimulatedFactory(@PathVariable("factoryId") final String factoryId) {
		final Factory factory = simulationService.getSimulatedFactory(factoryId);

		LOGGER.fine("Request: retrieve the simulated factory '" + factoryId + "' (" + (factory == null ? "not found" : "found") + ").");

		if (factory == null) {
			return ResponseEntity.notFound().build();
		}

		return ResponseEntity.ok(factory);
	}

	@GetMapping("/simulation/stop/{factoryId}")
	public boolean stopSimulation(@PathVariable("factoryId") final String factoryId) {
		LOGGER.info("Request: stop the simulation of '" + factoryId + "'.");

		return simulationService.stopSimulation(factoryId);
	}

	@GetMapping("/simulation")
	public List<String> getSimulatedFactoryIds() {
		LOGGER.info("Request: list of the simulated factories.");

		return simulationService.getSimulatedFactoryIds();
	}
}
