package fr.tp.inf112.projects.robotsim.remote;

import java.io.IOException;

import javax.swing.JOptionPane;

import fr.tp.inf112.projects.canvas.view.FileCanvasChooser;

/** Chooser of the models stored on the persistence server. */
public class RemoteFileCanvasChooser extends FileCanvasChooser {

	private final PersistenceClient client;

	public RemoteFileCanvasChooser(final String host,
								   final int port,
								   final String fileExtension,
								   final String documentTypeLabel) {
		super(fileExtension, documentTypeLabel);

		client = new PersistenceClient(host, port);
	}

	@Override
	protected String browseCanvases(final boolean open)
	throws IOException {
		if (open) {
			return chooseExistingFile();
		}

		return askNewFileName();
	}

	private String chooseExistingFile()
	throws IOException {
		final Object answer = client.sendRequest(new ListFilesRequest());

		if (!(answer instanceof String[])) {
			throw new IOException("Unexpected answer from the server when asking for the list of models.");
		}

		final String[] fileNames = (String[]) answer;

		if (fileNames.length == 0) {
			JOptionPane.showMessageDialog(getViewer(), "There is no saved model on the server yet.", "Open Canvas", JOptionPane.INFORMATION_MESSAGE);

			return null;
		}

		// an array of values gives a combo box
		return (String) JOptionPane.showInputDialog(getViewer(),
													"Choose the model to open:",
													"Open Canvas",
													JOptionPane.QUESTION_MESSAGE,
													null,
													fileNames,
													fileNames[0]);
	}

	private String askNewFileName() {
		// no values gives a text field
		final String fileName = JOptionPane.showInputDialog(getViewer(),
															"Name of the file in which the model is saved:",
															"Save Canvas",
															JOptionPane.QUESTION_MESSAGE);

		if (fileName == null || fileName.trim().isEmpty()) {
			return null;
		}

		if (fileName.indexOf('/') >= 0 || fileName.indexOf('\\') >= 0) {
			JOptionPane.showMessageDialog(getViewer(), "The file name must not contain any directory.", "Save Canvas", JOptionPane.ERROR_MESSAGE);

			return null;
		}

		return fileName.trim();
	}
}
