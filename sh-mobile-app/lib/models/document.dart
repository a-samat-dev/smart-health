/// One page of a document a user uploaded; its file is at /documents/{id}/pages/{pageNumber}.
class DocumentPage {
  const DocumentPage({required this.pageNumber, required this.fileName, required this.contentType, required this.fileSize});

  factory DocumentPage.fromJson(Map<String, dynamic> json) => DocumentPage(
        pageNumber: (json['pageNumber'] as num).toInt(),
        fileName: json['fileName'] as String,
        contentType: json['contentType'] as String,
        fileSize: (json['fileSize'] as num).toInt(),
      );

  final int pageNumber;
  final String fileName;
  final String contentType;
  final int fileSize;

  bool get isPdf => contentType == 'application/pdf';
}

/// A measured value or other result the document lists.
class DocumentFinding {
  const DocumentFinding({required this.name, this.value, this.unit, this.referenceRange, this.flag});

  factory DocumentFinding.fromJson(Map<String, dynamic> json) => DocumentFinding(
        name: json['name'] as String? ?? '',
        value: json['value'] as String?,
        unit: json['unit'] as String?,
        referenceRange: json['referenceRange'] as String?,
        flag: json['flag'] as String?,
      );

  final String name;
  final String? value;
  final String? unit;
  final String? referenceRange;

  /// LOW, NORMAL, HIGH or ABNORMAL, or null.
  final String? flag;

  /// Such as "5.4 mmol/L", or null when the document gives no value.
  String? get valueWithUnit {
    final text = [value, unit].where((part) => part != null && part.isNotEmpty).join(' ');
    return text.isEmpty ? null : text;
  }

  /// Whether the value is outside its reference range, so it stands out.
  bool get isOutOfRange => flag == 'LOW' || flag == 'HIGH' || flag == 'ABNORMAL';
}

/// What the AI read in a document. It explains the document; it does not diagnose.
class DocumentAnalysis {
  const DocumentAnalysis({
    required this.documentType,
    required this.title,
    required this.summary,
    required this.findings,
    this.documentDate,
  });

  factory DocumentAnalysis.fromJson(Map<String, dynamic> json) => DocumentAnalysis(
        documentType: json['documentType'] as String? ?? '',
        title: json['title'] as String? ?? '',
        documentDate: DateTime.tryParse(json['documentDate'] as String? ?? ''),
        summary: json['summary'] as String? ?? '',
        findings: (json['findings'] as List<dynamic>? ?? const [])
            .map((item) => DocumentFinding.fromJson(item as Map<String, dynamic>))
            .toList(),
      );

  final String documentType;
  final String title;

  /// When the document was issued, or null when it does not say.
  final DateTime? documentDate;
  final String summary;
  final List<DocumentFinding> findings;
}

/// A document a user uploaded, such as test results: its pages in order and its latest analysis.
class Document {
  const Document({
    required this.id,
    required this.ownerId,
    required this.title,
    required this.pages,
    required this.createdAt,
    this.appointmentId,
    this.analysisStatus,
    this.analysis,
    this.analyzedAt,
  });

  factory Document.fromJson(Map<String, dynamic> json) => Document(
        id: json['id'] as String,
        ownerId: json['ownerId'] as String,
        appointmentId: json['appointmentId'] as String?,
        title: json['title'] as String,
        pages: sortedPages((json['pages'] as List<dynamic>? ?? const [])
            .map((item) => DocumentPage.fromJson(item as Map<String, dynamic>))),
        analysisStatus: json['analysisStatus'] as String?,
        analysis: json['analysis'] == null ? null : DocumentAnalysis.fromJson(json['analysis'] as Map<String, dynamic>),
        analyzedAt: json['analyzedAt'] == null ? null : DateTime.parse(json['analyzedAt'] as String).toLocal(),
        createdAt: DateTime.parse(json['createdAt'] as String).toLocal(),
      );

  final String id;
  final String ownerId;

  /// The visit it is attached to, or null.
  final String? appointmentId;
  final String title;
  final List<DocumentPage> pages;

  /// ANALYZING, COMPLETED or FAILED, or null before the first analysis.
  final String? analysisStatus;

  /// The latest completed analysis, or null.
  final DocumentAnalysis? analysis;
  final DateTime? analyzedAt;
  final DateTime createdAt;

  /// Whether the analysis is still running, so its screen checks for the result.
  bool get isAnalyzing => analysisStatus == 'ANALYZING';

  bool get isAnalyzed => analysisStatus == 'COMPLETED';
}

/// The pages by their number, the order they were uploaded in.
List<DocumentPage> sortedPages(Iterable<DocumentPage> pages) =>
    pages.toList()..sort((a, b) => a.pageNumber.compareTo(b.pageNumber));

/// The documents newest first.
List<Document> newestFirst(Iterable<Document> documents) =>
    documents.toList()..sort((a, b) => b.createdAt.compareTo(a.createdAt));
