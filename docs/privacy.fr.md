# Confidentialité de Quotas

[English](privacy.md) · Pour la version Android Quotas 1.4 limitée à Codex.

Quotas est une application Android indépendante, non éditée par OpenAI. Elle ne comporte ni compte Quotas, ni serveur géré par le développeur, ni publicité, ni SDK d’analytique.

## Connexion et actualisation

Lorsque tu choisis de te connecter, Quotas ouvre la page de connexion OpenAI dans ton navigateur. Le moteur Codex App Server intégré utilise la session autorisée pour demander à OpenAI les quotas Codex du compte. Ces échanges sont soumis à la [politique de confidentialité d’OpenAI](https://openai.com/policies/privacy-policy/). Quotas ne demande pas ton mot de passe et n’envoie pas l’historique de tes relevés à un serveur Quotas. Avec un widget épinglé, l’app peut actualiser les quotas en arrière-plan.

## Sur ton téléphone

- Le moteur Codex conserve son fichier de session dans l’espace privé de l’application, hors sauvegarde Android. Quotas n’inclut pas les identifiants de session dans le résumé de diagnostic ni dans les exports CSV.
- Quotas conserve le dernier relevé réussi, son horodatage, les réglages d’affichage et de notifications, ainsi qu’un historique local. L’archive est chiffrée avec Android Keystore et n’est rouverte que pour le même compte Codex vérifié. La déconnexion retire le relevé visible et ferme la session locale, mais n’efface pas à elle seule l’archive chiffrée.
- Les relevés du widget peuvent être visibles sur l’écran d’accueil ou, si tu choisis de l’y ajouter, par toute personne qui voit ton écran verrouillé. Les notifications facultatives suivent tes réglages Android.
- Un export CSV ou un résumé de diagnostic n’est partagé qu’à ton initiative. La destination choisie peut conserver sa propre copie. Le mode démo utilise des valeurs fictives sans connexion à OpenAI.

## Effacement et assistance

Utilise **Historique → Effacer mon historique** avec le compte concerné. Effacer les données de l’app ou la désinstaller efface ses données locales, mais pas les fichiers déjà exportés. Pour gérer ou révoquer les accès côté OpenAI, utilise les paramètres de sécurité de ChatGPT. Pour toute question, utilise l’assistance du dépôt GitHub depuis lequel tu as téléchargé Quotas. Ne publie pas de mot de passe, de code de connexion, de jeton ou d’export dans une issue publique.
