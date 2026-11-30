# Robotic Factory

Course project in four stages. The stages are cumulative and tagged in git (`stage-1` to `stage-4`).

## Folders

- `fr.tp.inf112.projects.robotsim`: the simulator (Eclipse Java project).
- `fr.tp.slr201.projects.robotsim.service.simulation`: the simulation microservice (Spring Boot, Maven).

## Running the event-driven version

1. Start Zookeeper and the Kafka broker (`localhost:9092`).
2. Run `FactoryPersistenceServer` of the simulator project (port 8889).
3. Run `SimulationServiceApplication` of the microservice project (port 8080).
4. Run `SimulatorApplication` of the simulator project with the arguments `events localhost 8889 localhost 8080`.
5. Save the model with File > Save Canvas, then Animation > Start Animation.

The other modes of `SimulatorApplication` are `local` (default), `roundtrip`, `persistence` and `distributed`
(the viewer asks the microservice for the model instead of reading Kafka events).

## Kafka libraries of the simulator

Copy `kafka-clients` and `slf4j-api` from the `libs` folder of the Kafka installation into
`fr.tp.inf112.projects.robotsim/libs/kafka` and add them to the Java build path of the project.
