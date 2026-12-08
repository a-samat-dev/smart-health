import 'dart:typed_data';

import 'package:flutter_test/flutter_test.dart';
import 'package:sh_mobile_app/api/api_client.dart';
import 'package:sh_mobile_app/models/document.dart';
import 'package:sh_mobile_app/utils/documents.dart';

FilePart _page(String name, {int bytes = 10, String? contentType}) =>
    FilePart('files', name, Uint8List(bytes), contentType ?? pageContentType(name));

Map<String, dynamic> _documentJson({String id = 'd1', String createdAt = '2026-11-01T10:00:00Z'}) => {
      'id': id,
      'ownerId': 'u1',
      'appointmentId': null,
      'title': 'Blood test',
      'pages': [
        {'pageNumber': 2, 'fileName': 'b.png', 'contentType': 'image/png', 'fileSize': 20},
        {'pageNumber': 1, 'fileName': 'a.pdf', 'contentType': 'application/pdf', 'fileSize': 10},
      ],
      'analysisStatus': null,
      'analysis': null,
      'analyzedAt': null,
      'createdAt': createdAt,
    };

void main() {
  group('pagesError', () {
    test('accepts PDF, JPEG and PNG pages within the limits', () {
      expect(pagesError([_page('a.pdf'), _page('b.jpg'), _page('c.JPEG'), _page('d.png')]), isNull);
    });

    test('needs at least one page', () {
      expect(pagesError([]), 'Add at least one page.');
    });

    test('allows at most 20 pages', () {
      expect(pagesError(List.generate(20, (i) => _page('$i.png'))), isNull);
      expect(pagesError(List.generate(21, (i) => _page('$i.png'))), 'A document can have at most 20 pages.');
    });

    test('rejects other kinds of files', () {
      expect(pagesError([_page('a.pdf'), _page('notes.txt')]), 'Each page must be a PDF, JPEG or PNG.');
      expect(pagesError([_page('photo.heic')]), 'Each page must be a PDF, JPEG or PNG.');
    });

    test('allows at most 10 MB a page', () {
      expect(pagesError([_page('a.pdf', bytes: maxPageBytes)]), isNull);
      expect(pagesError([_page('a.pdf', bytes: maxPageBytes + 1)]), 'Each page must be at most 10 MB.');
    });

    test('allows at most 50 MB in all', () {
      expect(pagesError(List.generate(5, (i) => _page('$i.pdf', bytes: maxPageBytes))), isNull);
      expect(pagesError(List.generate(6, (i) => _page('$i.pdf', bytes: maxPageBytes))),
          'All pages together must be at most 50 MB.');
    });
  });

  group('pageContentType', () {
    test('follows the extension, in any case', () {
      expect(pageContentType('scan.PDF'), 'application/pdf');
      expect(pageContentType('photo.jpg'), 'image/jpeg');
      expect(pageContentType('photo.jpeg'), 'image/jpeg');
      expect(pageContentType('page.png'), 'image/png');
      expect(pageContentType('README'), 'application/octet-stream');
    });
  });

  group('movePage', () {
    test('moves a page up or down', () {
      expect(movePage(['a', 'b', 'c'], 1, -1), ['b', 'a', 'c']);
      expect(movePage(['a', 'b', 'c'], 1, 1), ['a', 'c', 'b']);
    });

    test('keeps the pages at either end', () {
      final pages = ['a', 'b', 'c'];
      expect(movePage(pages, 0, -1), same(pages));
      expect(movePage(pages, 2, 1), same(pages));
    });

    test('does not change the list it was given', () {
      final pages = ['a', 'b'];
      movePage(pages, 0, 1);
      expect(pages, ['a', 'b']);
    });
  });

  test('addPages keeps the order and stops at 20 pages', () {
    expect(addPages(['a'], ['b', 'c']), ['a', 'b', 'c']);
    final pages = addPages(List.generate(19, (i) => '$i'), ['x', 'y', 'z']);
    expect(pages, hasLength(maxDocumentPages));
    expect(pages.last, 'x');
  });

  group('Document', () {
    test('orders its pages by number', () {
      final document = Document.fromJson(_documentJson());
      expect(document.pages.map((page) => page.pageNumber), [1, 2]);
      expect(document.pages.first.isPdf, isTrue);
      expect(document.isAnalyzing, isFalse);
    });

    test('reads the analysis and its findings', () {
      final document = Document.fromJson({
        ..._documentJson(),
        'analysisStatus': 'COMPLETED',
        'analyzedAt': '2026-11-01T10:05:00Z',
        'analysis': {
          'documentType': 'Blood test',
          'title': 'Complete blood count',
          'documentDate': '2026-10-30',
          'language': 'en',
          'summary': 'Mostly normal.',
          'findings': [
            {'name': 'Hemoglobin', 'value': '110', 'unit': 'g/L', 'referenceRange': '120–160', 'flag': 'LOW'},
            {'name': 'Glucose', 'value': '5.0', 'unit': null, 'referenceRange': null, 'flag': 'NORMAL'},
            {'name': 'Urine color', 'value': null, 'unit': null, 'referenceRange': null, 'flag': null},
          ],
        },
      });
      final analysis = document.analysis!;
      expect(document.isAnalyzed, isTrue);
      expect(analysis.documentDate, DateTime(2026, 10, 30));
      expect(analysis.findings.map((f) => f.valueWithUnit), ['110 g/L', '5.0', null]);
      expect(analysis.findings.map((f) => f.isOutOfRange), [true, false, false]);
    });

    test('has no date when the document does not state one', () {
      final analysis = DocumentAnalysis.fromJson({'documentType': 'Note', 'title': 'Note', 'summary': '', 'findings': []});
      expect(analysis.documentDate, isNull);
    });
  });

  test('newestFirst sorts by when the documents were added', () {
    final documents = newestFirst([
      Document.fromJson(_documentJson(id: 'old', createdAt: '2026-10-01T00:00:00Z')),
      Document.fromJson(_documentJson(id: 'new', createdAt: '2026-12-01T00:00:00Z')),
    ]);
    expect(documents.map((document) => document.id), ['new', 'old']);
  });
}
