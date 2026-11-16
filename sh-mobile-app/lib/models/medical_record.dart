/// A file in a visit's medical record, such as a blood test.
class MedicalRecordDocument {
  const MedicalRecordDocument({
    required this.id,
    required this.fileName,
    required this.contentType,
    required this.fileSize,
    required this.createdAt,
  });

  factory MedicalRecordDocument.fromJson(Map<String, dynamic> json) => MedicalRecordDocument(
        id: json['id'] as String,
        fileName: json['fileName'] as String,
        contentType: json['contentType'] as String,
        fileSize: (json['fileSize'] as num).toInt(),
        createdAt: DateTime.parse(json['createdAt'] as String).toLocal(),
      );

  final String id;
  final String fileName;
  final String contentType;
  final int fileSize;
  final DateTime createdAt;

  bool get isPdf => contentType == 'application/pdf';
}

/// What the doctor wrote and attached for one visit.
class MedicalRecord {
  const MedicalRecord({required this.recommendation, required this.documents, this.aiRecommendation});

  factory MedicalRecord.fromJson(Map<String, dynamic> json) => MedicalRecord(
        recommendation: json['recommendation'] as String?,
        aiRecommendation: json['aiRecommendation'] as String?,
        documents: (json['documents'] as List<dynamic>)
            .map((item) => MedicalRecordDocument.fromJson(item as Map<String, dynamic>))
            .toList(),
      );

  final String? recommendation;
  final String? aiRecommendation;
  final List<MedicalRecordDocument> documents;

  MedicalRecord withDocuments(List<MedicalRecordDocument> documents) =>
      MedicalRecord(recommendation: recommendation, aiRecommendation: aiRecommendation, documents: documents);
}

class MedicalRecordAnalysis {
  const MedicalRecordAnalysis({required this.status, this.recommendation});

  factory MedicalRecordAnalysis.fromJson(Map<String, dynamic> json) => MedicalRecordAnalysis(
        status: json['status'] as String,
        recommendation: json['recommendation'] as String?,
      );

  final String status;
  final String? recommendation;
}
