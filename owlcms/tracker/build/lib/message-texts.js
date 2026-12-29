import { fillText } from './home-texts.js';

/**
 * The messages of the actions of the tracker and of its standard plugins. The server answers in English, and the answer is
 * translated for the page that asked: see server/plugin-texts.js. A message must be made with messageText, so that it is found.
 */
export const MESSAGE_TEXTS = {
	'Tracker.Message.Saved': '{0} was saved.',
	'Tracker.Message.DefaultsSaved': 'Defaults were saved for {0} option(s).',
	'Tracker.Message.DefaultsNotSaved': 'The defaults could not be saved: {0}',
	'Tracker.Message.NameNeeded': 'Please give a name with letters or digits.',
	'Tracker.Message.NameUsed': 'There is already one named {0}. Please give another name.',
	'Tracker.Message.Created': '{0} was created. Its files are in {1}',
	'Tracker.Message.Deleted': '{0} was deleted.',
	'Tracker.Message.NotDeleted': '{0} was not deleted. Close its files if they are open in another program. ({1})',
	'Tracker.Message.UploadFile': 'Upload a file ({0})',
	'Tracker.Message.Uploaded': 'Uploaded {0}',
	'Tracker.Message.BadFileName': '"{0}" cannot be used as a file name.',
	'Tracker.Message.FileType': 'Please choose a file of type {0}.',
	'Tracker.Message.FileEmpty': '{0} is empty.',
	'Tracker.Message.FileTooLarge': '{0} is too large (maximum {1} bytes).',
	'Tracker.Message.FileExists': '{0} already exists.',
	'Tracker.Message.ReplaceFile': 'Replace {0}?',
	// credentials
	'Tracker.Message.NoTemplate': 'There is no Excel template in {0}',
	'Tracker.Message.NoBadges': 'No badges to print: select a section, or change the filters',
	'Tracker.Message.NoTemplateToDownload': 'There is no template to download.',
	'Tracker.Message.NoTemplateToOpen': 'There is no template to open.',
	'Tracker.Message.NoBackground': 'There is no background to download.',
	'Tracker.Message.BackgroundUsed': '{0} is now the background',
	'Tracker.Message.OpenElsewhere': 'Templates can only be opened when the tracker runs on this computer. Use Download instead.',
	'Tracker.Message.NotOpened': 'Could not open {0}: {1}',
	'Tracker.Message.Opened': 'Opened {0}',
	'Tracker.Message.BadTemplate': '{0} is not a usable template: {1}',
	// team scoreboard
	'Tracker.Message.NoTeamResults': 'There are no team results to export.',
	// checkpoints
	'Tracker.Message.CheckpointsRunning': 'Stop checkpoints before changing the settings.',
	'Tracker.Message.BadInterval': 'The interval is a number of minutes, at least 1.',
	'Tracker.Message.NoAddress': 'Enter the OWLCMS address first.',
	'Tracker.Message.NoFolder': 'Choose an existing checkpoint folder first.',
	'Tracker.Message.CheckpointBusy': 'A checkpoint is being taken; try again in a moment.',
	'Tracker.Message.SecretRefused': 'OWLCMS refused the secret (missing or wrong token or PIN)',
	'Tracker.Message.AccessRefused': 'OWLCMS refused access (role or address not allowed)',
	'Tracker.Message.TooManyAttempts': 'OWLCMS is refusing attempts after repeated failures',
	'Tracker.Message.FolderNotListed': 'Cannot list {0}: {1}'
};

/** a message in English, with its values */
export function messageText(name, ...values) {
	return fillText(MESSAGE_TEXTS[`Tracker.Message.${name}`], ...values);
}
