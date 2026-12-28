/**
 * The language in an address is always written `lang`. The option and its saved value are named `language`, so that name is
 * also accepted when an address is read.
 */
export const languageIn = (searchParams) => searchParams.get('lang') || searchParams.get('language') || '';

/** the name, in an address, of an option */
export const urlName = (optionKey) => (optionKey === 'language' ? 'lang' : optionKey);
