package fr.tp.inf112.projects.robotsim.remote;

import java.io.IOException;

import fr.tp.inf112.projects.canvas.model.Canvas;
import fr.tp.inf112.projects.canvas.model.CanvasChooser;
import fr.tp.inf112.projects.canvas.model.impl.AbstractCanvasPersistenceManager;

/** Sends the models to the persistence server instead of using the files of this computer. */
public class RemoteFactoryPersistenceManager extends AbstractCanvasPersistenceManager {

	private final PersistenceClient client;

	public RemoteFactoryPersistenceManager(final CanvasChooser canvasChooser,
										   final String host,
										   final int port) {
		super(canvasChooser);

		client = new PersistenceClient(host, port);
	}

	@Override
	public Canvas read(final String canvasId)
	throws IOException {
		final Object answer = client.sendRequest(canvasId);

		if (!(answer instanceof Canvas)) {
			throw new IOException("Unexpected answer from the server when reading '" + canvasId + "'.");
		}

		return (Canvas) answer;
	}

	@Override
	public void persist(final Canvas canvasModel)
	throws IOException {
		final Object answer = client.sendRequest(canvasModel);

		if (!Boolean.TRUE.equals(answer)) {
			throw new IOException("The server did not confirm that the model '" + canvasModel.getId() + "' was saved.");
		}
	}

	@Override
	public boolean delete(final Canvas canvasModel)
	throws IOException {
		throw new UnsupportedOperationException("Deleting a model on the server is not supported.");
	}
}
