import { l as languageIn } from './url-language-Di9rgs0B.js';

function buildOptions({ scoreboard, url, reservedKeys = /* @__PURE__ */ new Set(), registry = null }) {
  const options = {};
  const optionTypes = {};
  if (registry) {
    const baseScoreboard = registry.getBaseScoreboard(scoreboard?.type);
    if (baseScoreboard?.config?.options && Array.isArray(baseScoreboard.config.options)) {
      for (const opt of baseScoreboard.config.options) {
        if (opt.key && opt.type) {
          optionTypes[opt.key] = opt.type;
        }
        if (opt.key && opt.default !== void 0) {
          options[opt.key] = opt.default;
        }
      }
    }
  }
  if (scoreboard?.config?.options && Array.isArray(scoreboard.config.options)) {
    for (const opt of scoreboard.config.options) {
      if (opt.key && opt.type) {
        optionTypes[opt.key] = opt.type;
      }
      if (opt.key && opt.default !== void 0) {
        options[opt.key] = opt.default;
      }
    }
  }
  const fop = url.searchParams.get("fop");
  if (fop && Array.isArray(scoreboard?.config?.options)) {
    for (const opt of scoreboard.config.options) {
      if (opt.key && opt.perPlatform && opt.platforms && Object.prototype.hasOwnProperty.call(opt.platforms, fop)) {
        options[opt.key] = opt.platforms[fop];
      }
    }
  }
  for (const [key, value] of url.searchParams.entries()) {
    if (reservedKeys.has(key)) continue;
    const declaredType = optionTypes[key];
    if (declaredType === "boolean") {
      options[key] = value === "true";
      continue;
    }
    if (declaredType === "number") {
      options[key] = !isNaN(value) && value !== "" ? parseFloat(value) : value;
      continue;
    }
    if (value === "true") options[key] = true;
    else if (value === "false") options[key] = false;
    else options[key] = value;
  }
  const language = languageIn(url.searchParams);
  if (language) {
    options.lang = language;
    options.language = language;
  }
  return options;
}

export { buildOptions as b };
//# sourceMappingURL=build-options-4i10R_Kb.js.map
