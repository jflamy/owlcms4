const languageIn = (searchParams) => searchParams.get("lang") || searchParams.get("language") || "";
const urlName = (optionKey) => optionKey === "language" ? "lang" : optionKey;

export { languageIn as l, urlName as u };
//# sourceMappingURL=url-language-Di9rgs0B.js.map
