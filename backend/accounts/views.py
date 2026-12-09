from datetime import datetime, time, timedelta

from django.conf import settings
from django.contrib.auth.tokens import default_token_generator
from django.utils.dateparse import parse_date
from django.core.mail import send_mail
from django.utils import timezone
from django.utils.encoding import force_bytes, force_str
from django.utils.http import urlsafe_base64_decode, urlsafe_base64_encode
from rest_framework import status
from rest_framework.authtoken.models import Token
from rest_framework.permissions import AllowAny, IsAuthenticated
from rest_framework.response import Response
from rest_framework.views import APIView

from accounts.permissions import IsAdminRole
from accounts.models import AuditLog, User

from .audit import record_audit

from .serializers import (
    AdminLoginSerializer,
    AuditLogSerializer,
    LoginSerializer,
    PasswordResetConfirmSerializer,
    PasswordResetRequestSerializer,
    ProfileUpdateSerializer,
    RegisterSerializer,
    UserSerializer,
)


class RegisterView(APIView):
    def post(self, request):
        serializer = RegisterSerializer(data=request.data)
        serializer.is_valid(raise_exception=True)
        user = serializer.save()
        token, _ = Token.objects.get_or_create(user=user)
        return Response(
            {"token": token.key, "user": UserSerializer(user).data},
            status=status.HTTP_201_CREATED,
        )


class LoginView(APIView):
    def post(self, request):
        serializer = LoginSerializer(data=request.data)
        serializer.is_valid(raise_exception=True)
        return Response(serializer.validated_data)


class AdminLoginView(APIView):
    def post(self, request):
        serializer = AdminLoginSerializer(data=request.data)
        serializer.is_valid(raise_exception=True)
        return Response(serializer.validated_data)


class LogoutView(APIView):
    permission_classes = [IsAuthenticated]

    def post(self, request):
        Token.objects.filter(user=request.user).delete()
        return Response({"detail": "Déconnecté."})


class PasswordResetRequestView(APIView):
    """Start reset without revealing whether an e-mail address has an account."""

    permission_classes = [AllowAny]
    GENERIC_MESSAGE = "Si un compte correspond à cette adresse, un lien de réinitialisation a été envoyé."

    @staticmethod
    def build_reset_link(user):
        uid = urlsafe_base64_encode(force_bytes(user.pk))
        token = default_token_generator.make_token(user)
        return f"rentgo://password-reset?uid={uid}&token={token}"

    def post(self, request):
        serializer = PasswordResetRequestSerializer(data=request.data)
        serializer.is_valid(raise_exception=True)
        email = serializer.validated_data["email"]
        user = User.objects.filter(email__iexact=email, is_active=True).first()

        if user is not None:
            reset_link = self.build_reset_link(user)
            subject = "RentGo — réinitialiser votre mot de passe"
            body = (
                "Bonjour,\n\n"
                "Ouvrez ce lien pour choisir un nouveau mot de passe :\n"
                f"{reset_link}\n\n"
                "Si vous n'êtes pas à l'origine de cette demande, ignorez ce message."
            )
            if settings.DEBUG:
                # Local development without SMTP: print only the reset link,
                # never the password or any auth token except the one-time reset token.
                print(f"RentGo password reset link: {reset_link}")
            else:
                from_email = getattr(settings, "DEFAULT_FROM_EMAIL", "noreply@rentgo.local")
                send_mail(subject, body, from_email, [user.email], fail_silently=True)

        return Response({"detail": self.GENERIC_MESSAGE}, status=status.HTTP_200_OK)


class PasswordResetConfirmView(APIView):
    permission_classes = [AllowAny]

    def post(self, request):
        serializer = PasswordResetConfirmSerializer(data=request.data)
        serializer.is_valid(raise_exception=True)
        uid = serializer.validated_data["uid"]
        token = serializer.validated_data["token"]
        password = serializer.validated_data["password"]

        try:
            user_id = force_str(urlsafe_base64_decode(uid))
            user = User.objects.get(pk=user_id, is_active=True)
        except (User.DoesNotExist, ValueError, TypeError, OverflowError):
            return Response(
                {"detail": "Lien de réinitialisation invalide ou expiré."},
                status=status.HTTP_400_BAD_REQUEST,
            )

        if not default_token_generator.check_token(user, token):
            return Response(
                {"detail": "Lien de réinitialisation invalide ou expiré."},
                status=status.HTTP_400_BAD_REQUEST,
            )

        user.set_password(password)
        user.save(update_fields=["password"])
        Token.objects.filter(user=user).delete()  # invalidate existing session token
        return Response({"detail": "Mot de passe réinitialisé. Reconnectez-vous."})


class AdminLogsView(APIView):
    """Filterable audit trail. Only events written for real actions are returned."""

    permission_classes = [IsAdminRole]

    def get(self, request):
        queryset = AuditLog.objects.select_related("actor").all()
        action = (request.query_params.get("action") or "").strip()
        action_prefix = (request.query_params.get("action_prefix") or "").strip()
        actor = (request.query_params.get("actor") or "").strip()
        target = (request.query_params.get("target") or "").strip()
        search = (request.query_params.get("search") or "").strip()
        start_date = (request.query_params.get("start_date") or "").strip()
        end_date = (request.query_params.get("end_date") or "").strip()

        if action:
            queryset = queryset.filter(action=action)
        if action_prefix:
            queryset = queryset.filter(action__istartswith=action_prefix)
        if actor:
            queryset = queryset.filter(actor_name__icontains=actor)
        if target:
            queryset = queryset.filter(target__icontains=target)
        if search:
            queryset = queryset.filter(action__icontains=search) | queryset.filter(
                actor_name__icontains=search
            ) | queryset.filter(target__icontains=search) | queryset.filter(
                ip_address__icontains=search
            )
        current_tz = timezone.get_current_timezone()
        if start_date:
            start_day = parse_date(start_date)
            if start_day is None:
                return Response({"start_date": "Date invalide (AAAA-MM-JJ)."}, status=status.HTTP_400_BAD_REQUEST)
            start_at = timezone.make_aware(datetime.combine(start_day, time.min), current_tz)
            queryset = queryset.filter(created_at__gte=start_at)
        if end_date:
            end_day = parse_date(end_date)
            if end_day is None:
                return Response({"end_date": "Date invalide (AAAA-MM-JJ)."}, status=status.HTTP_400_BAD_REQUEST)
            # inclusive local calendar day, implemented as [start, next_day)
            end_at = timezone.make_aware(
                datetime.combine(end_day + timedelta(days=1), time.min), current_tz
            )
            queryset = queryset.filter(created_at__lt=end_at)
        return Response(AuditLogSerializer(queryset, many=True).data)


class AdminAccountsView(APIView):
    """Admin account control: directory, search, filter, suspend/reactivate."""

    permission_classes = [IsAdminRole]

    def get(self, request):
        queryset = User.objects.all().order_by("username")
        scope = (request.query_params.get("scope") or "ALL").upper()
        if scope == "CLIENTS":
            queryset = queryset.filter(role=User.Role.CLIENT, is_active=True)
        elif scope == "CLIENT":
            queryset = queryset.filter(role=User.Role.CLIENT)
        elif scope == "ADMINS":
            queryset = queryset.filter(role=User.Role.ADMIN, is_active=True)
        elif scope == "ADMIN":
            queryset = queryset.filter(role=User.Role.ADMIN)
        elif scope == "SUSPENDED":
            queryset = queryset.filter(is_active=False)
        search = (request.query_params.get("search") or "").strip()
        if search:
            queryset = queryset.filter(
                username__icontains=search
            ) | queryset.filter(
                email__icontains=search
            ) | queryset.filter(
                first_name__icontains=search
            ) | queryset.filter(
                last_name__icontains=search
            ) | queryset.filter(
                phone__icontains=search
            )
        return Response(UserSerializer(queryset, many=True).data)

    @staticmethod
    def _target(request, pk):
        try:
            return User.objects.get(pk=pk)
        except (User.DoesNotExist, ValueError, TypeError):
            return None


class AdminSuspendAccountView(APIView):
    permission_classes = [IsAdminRole]

    def post(self, request, pk=None):
        target = AdminAccountsView._target(request, pk)
        if target is None:
            return Response({"detail": "Compte introuvable."}, status=status.HTTP_404_NOT_FOUND)

        reason = str(request.data.get("reason") or "").strip()
        if not reason:
            return Response({"detail": "Le motif est obligatoire."}, status=status.HTTP_400_BAD_REQUEST)
        if len(reason) > 500:
            return Response({"detail": "Motif trop long (500 caractères maximum)."}, status=status.HTTP_400_BAD_REQUEST)
        if target.pk == request.user.pk:
            return Response({"detail": "Vous ne pouvez pas suspendre votre propre compte."}, status=status.HTTP_400_BAD_REQUEST)
        if target.role == User.Role.ADMIN and target.is_active:
            remaining_admins = User.objects.filter(
                role=User.Role.ADMIN, is_active=True
            ).exclude(pk=target.pk).exists()
            if not remaining_admins:
                return Response(
                    {"detail": "Impossible de suspendre le dernier administrateur actif."},
                    status=status.HTTP_400_BAD_REQUEST,
                )

        target.is_active = False
        target.suspended_reason = reason
        target.suspended_at = timezone.now()
        target.save(update_fields=["is_active", "suspended_reason", "suspended_at", "updated_at"])
        Token.objects.filter(user=target).delete()  # revoke active sessions
        record_audit(
            request,
            "account.suspend",
            target=f"{target.username} ({target.role}) · motif : {reason}",
        )
        return Response(UserSerializer(target).data)


class AdminReactivateAccountView(APIView):
    permission_classes = [IsAdminRole]

    def post(self, request, pk=None):
        target = AdminAccountsView._target(request, pk)
        if target is None:
            return Response({"detail": "Compte introuvable."}, status=status.HTTP_404_NOT_FOUND)
        target.is_active = True
        target.suspended_reason = ""
        target.suspended_at = None
        target.save(update_fields=["is_active", "suspended_reason", "suspended_at", "updated_at"])
        record_audit(request, "account.reactivate", target=f"{target.username} ({target.role})")
        return Response(UserSerializer(target).data)


class AdminClientsView(APIView):
    permission_classes = [IsAdminRole]

    def get(self, request):
        users = User.objects.filter(role=User.Role.CLIENT).order_by("username")
        return Response(UserSerializer(users, many=True).data)


class MeView(APIView):
    permission_classes = [IsAuthenticated]

    def get(self, request):
        return Response(UserSerializer(request.user).data)

    def patch(self, request):
        serializer = ProfileUpdateSerializer(data=request.data, context={"request": request})
        serializer.is_valid(raise_exception=True)
        user = request.user
        for field, value in serializer.validated_data.items():
            setattr(user, field, value)
        fields = list(serializer.validated_data.keys())
        if fields:
            user.save(update_fields=fields)
        return Response(UserSerializer(user).data)

    def put(self, request):
        return self.patch(request)
