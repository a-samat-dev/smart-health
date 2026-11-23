import 'dart:typed_data';

import 'package:flutter/material.dart';
import 'package:pdfrx/pdfrx.dart';
import 'package:share_plus/share_plus.dart';

import 'common.dart';
import '../i18n/language.dart';

/// Opens a file from the API full screen: a PDF page by page, or an image that can be zoomed. Share saves it to
/// the phone or sends it to another app.
Future<void> openFile(BuildContext context,
        {required Future<Uint8List> Function() load, required String fileName, required String contentType}) =>
    Navigator.of(context).push(MaterialPageRoute<void>(
      builder: (_) => FileViewerScreen(load: load, fileName: fileName, contentType: contentType),
    ));

class FileViewerScreen extends StatefulWidget {
  const FileViewerScreen({super.key, required this.load, required this.fileName, required this.contentType});

  final Future<Uint8List> Function() load;
  final String fileName;
  final String contentType;

  @override
  State<FileViewerScreen> createState() => _FileViewerScreenState();
}

class _FileViewerScreenState extends State<FileViewerScreen> {
  late final Future<Uint8List> _file = widget.load();

  Future<void> _share(Uint8List bytes) => SharePlus.instance.share(ShareParams(
        files: [XFile.fromData(bytes, mimeType: widget.contentType, name: widget.fileName)],
        fileNameOverrides: [widget.fileName],
      ));

  @override
  Widget build(BuildContext context) => FutureBuilder<Uint8List>(
        future: _file,
        builder: (context, snapshot) {
          final bytes = snapshot.data;
          return Scaffold(
            appBar: AppBar(
              title: Text(widget.fileName, overflow: TextOverflow.ellipsis),
              actions: [
                if (bytes != null)
                  IconButton(tooltip: t('Share or save'), icon: Icon(Icons.ios_share), onPressed: () => _share(bytes)),
              ],
            ),
            body: snapshot.hasError
                ? Padding(padding: const EdgeInsets.all(16), child: ErrorMessage(snapshot.error))
                : bytes == null
                    ? const Center(child: CircularProgressIndicator())
                    : widget.contentType == 'application/pdf'
                        ? PdfViewer.data(
                            bytes,
                            sourceName: widget.fileName,
                            params: PdfViewerParams(
                              // A damaged file still downloaded fine, so Share can hand it to another app.
                              errorBannerBuilder: (context, error, stackTrace, documentRef) => Padding(
                                padding: EdgeInsets.all(16),
                                child: ErrorMessage(t('This PDF cannot be shown here. Use the share button to open it in another app.')),
                              ),
                            ),
                          )
                        : InteractiveViewer(maxScale: 5, child: Center(child: Image.memory(bytes))),
          );
        },
      );
}
