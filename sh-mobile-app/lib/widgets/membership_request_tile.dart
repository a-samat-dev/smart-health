import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../api/clinic_api.dart';
import '../models/clinic.dart';
import '../utils/dates.dart';
import 'common.dart';
import '../i18n/language.dart';

/// A request between a clinic and a doctor, seen by one side (forClinic, or the doctor's). The side that was asked
/// accepts or declines; the side that asked can cancel while it is pending.
class MembershipRequestTile extends StatefulWidget {
  const MembershipRequestTile({super.key, required this.request, required this.forClinic, required this.onDecided});

  final MembershipRequest request;
  final bool forClinic;
  final ValueChanged<MembershipRequest> onDecided;

  @override
  State<MembershipRequestTile> createState() => _MembershipRequestTileState();
}

class _MembershipRequestTileState extends State<MembershipRequestTile> {
  bool _busy = false;
  Object? _error;

  Future<void> _decide(String status) async {
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      widget.onDecided(await ClinicApi.decideRequest(widget.request.id, status));
    } catch (error) {
      if (mounted) {
        setState(() {
          _error = error;
          _busy = false;
        });
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    final request = widget.request;
    final isAsked = request.isInvitation ? !widget.forClinic : widget.forClinic;
    final title = widget.forClinic
        ? t(request.isInvitation ? 'Invited Dr. {name}' : 'Dr. {name} asks to join', {'name': request.doctorName})
        : t(request.isInvitation ? '{clinic} invites you to join' : 'You asked to join {clinic}', {'clinic': request.clinicName});
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 8),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          InkWell(
            onTap: () => context.push(widget.forClinic ? '/doctors/${request.doctorId}' : '/clinics/${request.clinicId}'),
            child: Text(title, style: const TextStyle(fontWeight: FontWeight.w700)),
          ),
          Hint(formatDate(request.createdAt), padding: EdgeInsets.zero),
          if (request.message != null) Text('“${request.message}”'),
          ErrorMessage(_error),
          if (request.status == 'PENDING')
            Wrap(
              spacing: 8,
              children: isAsked
                  ? [
                      FilledButton(onPressed: _busy ? null : () => _decide('ACCEPTED'), child: Text(t('Accept'))),
                      OutlinedButton(onPressed: _busy ? null : () => _decide('DECLINED'), child: Text(t('Decline'))),
                    ]
                  : [
                      OutlinedButton(
                        onPressed: _busy ? null : () => _decide('CANCELLED'),
                        child: Text(request.isInvitation ? t('Withdraw invitation') : t('Cancel request')),
                      ),
                    ],
            ),
        ],
      ),
    );
  }
}
