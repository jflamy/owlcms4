import { Z as noop } from './context-BKgtwneT.js';
import './utils-CfD4IOlG.js';

const is_legacy = noop.toString().includes("$$") || /function \w+\(\) \{\}/.test(noop.toString());
if (is_legacy) {
  ({
    url: new URL("https://example.com")
  });
}
//# sourceMappingURL=state.svelte-qG0JgCIo.js.map
