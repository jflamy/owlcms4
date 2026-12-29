import { m as messageText } from './scoreboard-registry-BiWhTsEx.js';

const LIST_FILES = "listOptionFiles";
const SAVE_FILE = "saveOptionFile";
function withUploadButton(option) {
  if (!option?.upload) return option;
  const button = {
    action: SAVE_FILE,
    label: "Upload",
    title: messageText("UploadFile", option.upload.accept),
    upload: true,
    confirmOverwrite: true,
    accept: option.upload.accept,
    maxFileBytes: option.upload.maxFileBytes,
    params: { uploadOption: option.key }
  };
  return { refreshButton: false, ...option, refreshAction: LIST_FILES, actions: [...option.actions || [], button] };
}

export { LIST_FILES as L, SAVE_FILE as S, withUploadButton as w };
//# sourceMappingURL=plugin-upload-DkNvcyOR.js.map
