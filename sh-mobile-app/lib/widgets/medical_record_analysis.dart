import 'dart:async';

import 'package:flutter/material.dart';

import '../api/medical_record_api.dart';
import '../models/medical_record.dart';
import 'common.dart';
import '../i18n/language.dart';

/// The patient can consent here as well as on the push, and both participants can read the result.
class MedicalRecordAnalysisView extends StatefulWidget {
  const MedicalRecordAnalysisView({
    super.key,
    required this.appointmentId,
    required this.record,
    required this.isPatient,
  });

  final String appointmentId;
  final MedicalRecord? record;
  final bool isPatient;

  @override
  State<MedicalRecordAnalysisView> createState() => _MedicalRecordAnalysisViewState();
}

class _MedicalRecordAnalysisViewState extends State<MedicalRecordAnalysisView> {
  MedicalRecordAnalysis? _analysis;
  Object? _error;
  Timer? _poll;
  bool _loading = false;
  bool _requesting = false;
  bool _declined = false;
  int _version = 0;

  @override
  void initState() {
    super.initState();
    _load();
  }

  @override
  void didUpdateWidget(MedicalRecordAnalysisView oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.appointmentId != widget.appointmentId ||
        oldWidget.record?.recommendation != widget.record?.recommendation ||
        oldWidget.record?.aiRecommendation != widget.record?.aiRecommendation) {
      _analysis = null;
      _declined = false;
      _load();
    }
  }

  @override
  void dispose() {
    _poll?.cancel();
    super.dispose();
  }

  Future<void> _load() async {
    final version = ++_version;
    _poll?.cancel();
    if (widget.record?.recommendation == null) {
      setState(() {
        _analysis = null;
        _loading = false;
        _requesting = false;
      });
      return;
    }
    setState(() {
      _loading = true;
      _requesting = false;
    });
    try {
      final analysis = await MedicalRecordApi.getAnalysis(widget.appointmentId);
      if (!mounted || version != _version) return;
      setState(() {
        _analysis = analysis;
        _error = null;
      });
      if (analysis?.status == 'REQUESTED') _poll = Timer(const Duration(seconds: 5), _load);
    } catch (error) {
      if (mounted && version == _version) setState(() => _error = error);
    }
    if (mounted && version == _version) setState(() => _loading = false);
  }

  Future<void> _request() async {
    final version = ++_version;
    _poll?.cancel();
    setState(() {
      _requesting = true;
      _loading = false;
      _error = null;
    });
    try {
      final analysis = await MedicalRecordApi.requestAnalysis(widget.appointmentId);
      if (!mounted || version != _version) return;
      setState(() => _analysis = analysis);
      _poll?.cancel();
      _poll = Timer(const Duration(seconds: 5), _load);
    } catch (error) {
      if (mounted && version == _version) setState(() => _error = error);
    }
    if (mounted && version == _version) setState(() => _requesting = false);
  }

  @override
  Widget build(BuildContext context) {
    final text = _analysis?.recommendation ?? widget.record?.aiRecommendation;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        if (text != null) SelectableText(text),
        if (_analysis?.status == 'REQUESTED')
          Hint(t('Analyzing the recommendation. We will notify you when it is ready.'))
        else if (_loading)
          Hint(t('Loading analysis…'))
        else if (widget.record?.recommendation == null)
          Hint(t('Available once the specialist writes a recommendation.'))
        else if (widget.isPatient && text == null && !_declined) ...[
          Text(t('You got recommendations from a specialist, do you want us to analyze it?')),
          Hint(t('Your specialist’s recommendation will be sent to OpenAI. Reminders follow the instructions in it.')),
          Wrap(
            spacing: 12,
            children: [
              FilledButton(onPressed: _requesting ? null : _request, child: Text(_requesting ? t('Requesting…') : t('Yes'))),
              TextButton(
                onPressed: _requesting ? null : () => setState(() => _declined = true),
                child: Text(t('No')),
              ),
            ],
          ),
        ] else if (text == null)
          Hint(t('No AI analysis requested.')),
        ErrorMessage(_error),
        if (_error != null) TextButton(onPressed: _load, child: Text(t('Retry'))),
      ],
    );
  }
}
