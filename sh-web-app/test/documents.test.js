import assert from 'node:assert/strict';
import { test } from 'node:test';
import { flagClass, isAnalyzing, movePage, pagesError } from '../src/utils/documents.js';

const file = (type = 'application/pdf', size = 1024) => ({ type, size });

test('accepts 1 to 20 PDFs, JPEGs and PNGs within the size limits', () => {
  assert.equal(pagesError([file(), file('image/jpeg'), file('image/png')]), null);
  assert.equal(pagesError([]), 'Add at least one page.');
  assert.equal(pagesError(Array.from({ length: 21 }, () => file())), 'A document can have at most 20 pages.');
  assert.equal(pagesError([file('text/plain')]), 'Each page must be a PDF, JPEG or PNG.');
  assert.equal(pagesError([file('image/png', 10 * 1024 * 1024 + 1)]), 'Each page must be at most 10 MB.');
  assert.equal(pagesError(Array.from({ length: 6 }, () => file('image/png', 9 * 1024 * 1024))),
    'All pages together must be at most 50 MB.');
});

test('moves a page up or down, and not past either end', () => {
  assert.deepEqual(movePage(['a', 'b', 'c'], 2, -1), ['a', 'c', 'b']);
  assert.deepEqual(movePage(['a', 'b', 'c'], 0, 1), ['b', 'a', 'c']);
  const pages = ['a', 'b'];
  assert.equal(movePage(pages, 0, -1), pages);
  assert.equal(movePage(pages, 1, 1), pages);
});

test('knows a running analysis and marks values outside the range', () => {
  assert.equal(isAnalyzing({ analysisStatus: 'ANALYZING' }), true);
  assert.equal(isAnalyzing({ analysisStatus: 'COMPLETED' }), false);
  assert.equal(isAnalyzing(null), false);
  assert.equal(flagClass('HIGH'), 'finding-flag finding-flag-out');
  assert.equal(flagClass('NORMAL'), 'finding-flag finding-flag-normal');
  assert.equal(flagClass(null), 'finding-flag');
});
