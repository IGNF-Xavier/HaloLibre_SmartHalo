# Protocole Bluetooth du SmartHalo 1

Établi à partir du micrologiciel publié. Poignée de main sans inversion d'octets : variante confirmée sur un appareil réel. Les autres commandes sont vérifiées contre un appareil simulé (`core/src/test/kotlin/org/halolibre/core/FakeHalo.kt`).

## Service et caractéristiques

Base : `9254XXXX-d6ed-4617-a4b4-d749f57710ce`. UUID annoncé : `0x5348`.

| XXXX | Rôle |
|---|---|
| `0000` | Service |
| `0001` | Contrôle des commandes et des réponses |
| `0010` à `0013` | Blocs de données des commandes et des réponses |
| `0101` | Contrôle des événements spontanés |
| `0110` à `0113` | Blocs des événements spontanés |

## Trames

Un message de 1 à 80 octets est découpé en blocs de 20 octets, le dernier complété par des zéros. On écrit les blocs dans l'ordre sur `0010`…, puis le contrôle : `[longueur, chiffré (0 ou 1), 0, 0]`. La réponse arrive de la même façon : blocs, puis contrôle. Une seule commande à la fois.

## Session chiffrée

1. `[0,1]` en clair. Réponse : `[0, clé publique P-256 X||Y (64 octets), graine (4 octets)]`.
2. `[0,2, clé publique du téléphone (64 octets)]` en clair. La réponse est déjà chiffrée.
3. Secret ECDH (32 octets). La graine remplace les octets 16 à 19.
4. Clé AES-128 : octets 0 à 15. Vecteur initial : octets 16 à 31.
5. Chaque message : AES-128-CBC, bourrage PKCS#7, même vecteur pour toute la session.

Limites : les clés publiques ne sont pas authentifiées et le vecteur initial ne change pas pendant la session.

Sans identification, l'appareil coupe la liaison après 60 s.

## Messages

`[service, commande, arguments…]`. La réponse commence par un code : `0` réussi, `1` échec, `2` refusé, `3` non pris en charge. Les entiers sur 16 bits sont envoyés octet fort en premier. La liste complète des commandes utilisées est dans `core/src/main/kotlin/org/halolibre/core/Commands.kt`.

| Service | Domaine |
|---|---|
| 0 | Identification : versions, clés, mot de passe, numéro de série |
| 1 | Affichage et feu |
| 2 | Son |
| 3 | Alarme |
| 4 | Appareil |

La commande de passage en mode mise à jour du micrologiciel n'est volontairement pas exposée.

## Mot de passe

- `[0,3, mot de passe]` identifie. Un mot de passe vide convient à un appareil non protégé.
- `[0,4, 32 octets]` définit ; sans argument, il le retire (et efface alarme et nom).
- HaloLibre envoie le SHA-256 de la phrase saisie, ou les 32 octets d'une saisie de 64 caractères hexadécimaux.
- Réinitialisation : `[0,6]` renvoie une graine de 4 octets ; `[0,7, SHA-256(graine + constante)]` efface le mot de passe enregistré. L'ancien reste actif en mémoire jusqu'au redémarrage complet.

## Alarme

Chaque réglage ou armement demande d'abord une graine `[3,1]`. Le réglage `[3,3, graine, code, nombre d'appuis, mode, sévérité]` **remplace** le code : il faut le renvoyer à chaque fois. Code : bit *i* à 1 si l'appui *i* est long ; exactement 5 appuis. Modes : `0` manuel, `1` armement 5 s après la déconnexion, `2` en plus selon la force du signal. L'identification désarme.

## Tapotements

Appui long au-delà de 300 ms, rythme terminé après 500 ms sans appui, 8 appuis au maximum. Le micrologiciel traite dans cet ordre : code d'alarme (exactement 5 appuis, consommé s'il est reconnu, et tous les rythmes de 5 appuis quand l'alarme est armée), raccourcis internes (`LLLSSSS`, `LLLLSSS`, et `SS` sans identification), puis envoi à l'application.

Quand l'application est identifiée, `SS` bascule le feu **et** est transmis. La commande `[1,30,1]` supprime la bascule jusqu'à la déconnexion ; `[1,30,0]` la rétablit.

Alarme armée : 4 essais faux tolérés, le suivant déclenche la sirène. Le compteur est réinitialisé 15 s après le dernier essai faux.

## Événements

Envoyés seulement après identification et hors mode transport : `[0, appuis, nombre]` (tactile), `[1, armée]`, `[2, en mouvement]`, `[3, réglage, allumé, au toucher]` (feu), `[4, charge, température, branché]`.

**Ne journalisez jamais** le contenu des commandes `[0,3]` et `[0,4]` ni le code d'alarme.
