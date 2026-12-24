const nativeImport = new Function('address', 'return import(address)');

/** Import a file that is not in the build, given its file: address. Written this way, Vite leaves the import to Node. */
export const importFile = (address) => nativeImport(address);
