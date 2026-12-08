// Rules for the documents users upload, the same the service applies, so mistakes show before uploading.

export const MAX_PAGES = 20;
export const MAX_FILE_SIZE = 10 * 1024 * 1024;
export const MAX_TOTAL_SIZE = 50 * 1024 * 1024;
export const ACCEPTED_TYPES = ['application/pdf', 'image/jpeg', 'image/png'];

/**
 * Why the files cannot be one document's pages, as an English text for t(), or null when they can. The service
 * reads each file's kind from its content; the browser's type is a first check.
 */
export function pagesError(files) {
  if (files.length === 0) return 'Add at least one page.';
  if (files.length > MAX_PAGES) return 'A document can have at most 20 pages.';
  if (files.some((file) => !ACCEPTED_TYPES.includes(file.type))) return 'Each page must be a PDF, JPEG or PNG.';
  if (files.some((file) => file.size > MAX_FILE_SIZE)) return 'Each page must be at most 10 MB.';
  if (files.reduce((total, file) => total + file.size, 0) > MAX_TOTAL_SIZE) return 'All pages together must be at most 50 MB.';
  return null;
}

/** The files with the one at index moved by delta places, -1 up or 1 down; unchanged at either end. */
export function movePage(files, index, delta) {
  const target = index + delta;
  if (target < 0 || target >= files.length) return files;
  const moved = [...files];
  [moved[index], moved[target]] = [moved[target], moved[index]];
  return moved;
}

/** Whether the document is still being analyzed, so its page should check for the result. */
export const isAnalyzing = (document) => document?.analysisStatus === 'ANALYZING';

/** The CSS class of a finding's flag: low and high values stand out. */
export function flagClass(flag) {
  if (flag === 'LOW' || flag === 'HIGH' || flag === 'ABNORMAL') return 'finding-flag finding-flag-out';
  if (flag === 'NORMAL') return 'finding-flag finding-flag-normal';
  return 'finding-flag';
}
