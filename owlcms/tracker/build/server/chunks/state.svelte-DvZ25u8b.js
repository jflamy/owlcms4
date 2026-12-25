import { a6 as noop } from './context-BZIiBqny.js';
import './utils-q6LNah2Q.js';

const is_legacy = noop.toString().includes("$$") || /function \w+\(\) \{\}/.test(noop.toString());
if (is_legacy) {
  ({
    url: new URL("https://example.com")
  });
}
//# sourceMappingURL=state.svelte-DvZ25u8b.js.map
