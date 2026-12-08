import 'package:file_picker/file_picker.dart';

import '../api/api_client.dart';
import '../i18n/language.dart';
import 'files.dart';

// Rules for the documents users upload, the same the service applies, so mistakes show before uploading.

const maxDocumentPages = 20;
const maxPageBytes = 10 * 1024 * 1024;
const maxDocumentBytes = 50 * 1024 * 1024;
const acceptedPageTypes = {'application/pdf', 'image/jpeg', 'image/png'};

const _pageTypes = {'pdf': 'application/pdf', 'jpg': 'image/jpeg', 'jpeg': 'image/jpeg', 'png': 'image/png'};

/// Why the files cannot be one document's pages, as an English text for t(), or null when they can. The service
/// reads each file's kind from its content; the extension is a first check.
String? pagesError(List<FilePart> pages) {
  if (pages.isEmpty) return 'Add at least one page.';
  if (pages.length > maxDocumentPages) return 'A document can have at most 20 pages.';
  if (pages.any((page) => !acceptedPageTypes.contains(page.contentType))) return 'Each page must be a PDF, JPEG or PNG.';
  if (pages.any((page) => page.bytes.length > maxPageBytes)) return 'Each page must be at most 10 MB.';
  if (pages.fold<int>(0, (total, page) => total + page.bytes.length) > maxDocumentBytes) {
    return 'All pages together must be at most 50 MB.';
  }
  return null;
}

/// The pages with the one at index moved by delta places, -1 up or 1 down; unchanged at either end.
List<T> movePage<T>(List<T> pages, int index, int delta) {
  final target = index + delta;
  if (index < 0 || index >= pages.length || target < 0 || target >= pages.length) return pages;
  final moved = [...pages];
  final page = moved[index];
  moved[index] = moved[target];
  moved[target] = page;
  return moved;
}

/// The pages with the added ones after them, up to the most a document can have.
List<T> addPages<T>(List<T> pages, List<T> added) => [...pages, ...added].take(maxDocumentPages).toList();

/// The content type for the file name's extension, or a generic one that pagesError rejects.
String pageContentType(String fileName) {
  final dot = fileName.lastIndexOf('.');
  return _pageTypes[dot < 0 ? '' : fileName.substring(dot + 1).toLowerCase()] ?? 'application/octet-stream';
}

/// Lets the user choose one or more PDF, JPEG or PNG files as pages, in the order chosen; empty when they cancel.
/// A file larger than a page may be is refused before it is read.
Future<List<FilePart>> pickPages() async {
  final files = await FilePicker.pickFiles(type: FileType.custom, allowedExtensions: const ['pdf', 'jpg', 'jpeg', 'png']);
  for (final file in files) {
    if ((await file.length() ?? 0) > maxPageBytes) {
      throw FileChoiceError(t('Each page must be at most 10 MB.'));
    }
  }
  return [
    for (final file in files) FilePart('files', file.name, await file.readAsBytes(), pageContentType(file.name)),
  ];
}
