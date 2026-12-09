from django.contrib.auth import authenticate
from django.db.models import Q
from rest_framework import serializers
from rest_framework.authtoken.models import Token
from rest_framework.exceptions import PermissionDenied

from .models import AuditLog, User


def authenticate_username_or_email(identifier, password):
    value = (identifier or "").strip()
    match = User.objects.filter(
        Q(username__iexact=value) | Q(email__iexact=value)
    ).first()
    username = match.username if match else value
    return authenticate(username=username, password=password)


class AuditLogSerializer(serializers.ModelSerializer):
    class Meta:
        model = AuditLog
        fields = [
            "id",
            "actor",
            "actor_name",
            "action",
            "target",
            "ip_address",
            "created_at",
        ]
        read_only_fields = fields


class UserSerializer(serializers.ModelSerializer):
    role = serializers.CharField(read_only=True)
    display_name = serializers.CharField(read_only=True)

    class Meta:
        model = User
        fields = [
            "id",
            "username",
            "email",
            "first_name",
            "last_name",
            "phone",
            "role",
            "is_active",
            "suspended_reason",
            "suspended_at",
            "display_name",
            "date_joined",
        ]
        read_only_fields = ["id", "date_joined"]


class RegisterSerializer(serializers.ModelSerializer):
    """Public registration always creates a CLIENT, even if 'role' is sent."""

    password = serializers.CharField(write_only=True, min_length=8)
    email = serializers.EmailField(required=True)

    class Meta:
        model = User
        fields = [
            "id",
            "username",
            "email",
            "password",
            "first_name",
            "last_name",
            "phone",
        ]
        read_only_fields = ["id"]

    def validate_username(self, value):
        if User.objects.filter(username__iexact=value).exists():
            raise serializers.ValidationError("Ce nom d'utilisateur existe déjà.")
        return value

    def validate_email(self, value):
        if User.objects.filter(email__iexact=value).exists():
            raise serializers.ValidationError("Cette adresse email est déjà utilisée.")
        return value

    def create(self, validated_data):
        password = validated_data.pop("password")
        user = User(role=User.Role.CLIENT, **validated_data)
        user.set_password(password)
        user.save()
        return user


class PasswordResetRequestSerializer(serializers.Serializer):
    """Password reset request; responses intentionally do not reveal accounts."""

    email = serializers.EmailField(required=True)


class PasswordResetConfirmSerializer(serializers.Serializer):
    uid = serializers.CharField(required=True)
    token = serializers.CharField(required=True)
    password = serializers.CharField(required=True, min_length=8, write_only=True)


class ProfileUpdateSerializer(serializers.Serializer):
    """Fields a signed-in client may safely edit; role/admin status stay server-side."""

    email = serializers.EmailField(required=False)
    first_name = serializers.CharField(required=False, allow_blank=True, max_length=150)
    last_name = serializers.CharField(required=False, allow_blank=True, max_length=150)
    phone = serializers.CharField(required=False, allow_blank=True, max_length=30)

    def validate_email(self, value):
        request = self.context.get("request")
        queryset = User.objects.filter(email__iexact=value)
        if request and request.user.is_authenticated:
            queryset = queryset.exclude(pk=request.user.pk)
        if queryset.exists():
            raise serializers.ValidationError("Cette adresse email est déjà utilisée.")
        return value


class LoginSerializer(serializers.Serializer):
    username = serializers.CharField()
    password = serializers.CharField(write_only=True, style={"input_type": "password"})

    def validate(self, attrs):
        user = authenticate_username_or_email(
            attrs.get("username"), attrs.get("password")
        )
        if not user:
            raise serializers.ValidationError("Identifiants invalides.")
        if not user.is_active:
            raise serializers.ValidationError("Ce compte est désactivé.")
        if user.role != User.Role.CLIENT:
            raise PermissionDenied("Utilisez la connexion administrateur.")
        token, _ = Token.objects.get_or_create(user=user)
        return {"token": token.key, "user": UserSerializer(user).data}


class AdminLoginSerializer(serializers.Serializer):
    username = serializers.CharField()
    password = serializers.CharField(write_only=True, style={"input_type": "password"})

    def validate(self, attrs):
        user = authenticate_username_or_email(
            attrs.get("username"), attrs.get("password")
        )
        if not user:
            raise serializers.ValidationError("Identifiants administrateur invalides.")
        if not user.is_active or user.role not in (User.Role.ADMIN, User.Role.AGENCE):
            raise PermissionDenied("Accès administrateur refusé.")
        token, _ = Token.objects.get_or_create(user=user)
        return {"token": token.key, "user": UserSerializer(user).data}
