# Gachamélia


Transforme ton serveur Discord en *gacha* géant !


**Gachamélia** est un bot Discord qui va transformer ton serveur en un véritable *gacha* ! Cet outil est développé par la branche **CILA** de l'association **Camélia Studio**.

## Configuration

Le bot utilise l'API du backoffice comme source de vérité.

Variables requises :

- `BOT_TOKEN`
- `API_BASE_URL`
- `API_CLIENT_ID`
- `API_CLIENT_SECRET`
- `XP_EMOJI`
- `APP_VERSION`
- `APP_DESCRIPTION`

Variables runtime optionnelles :

- `CATALOGUE_REFRESH_INTERVAL_MINUTES` : fréquence de synchronisation des catalogues, `5` par défaut.
- `MEMBER_SYNC_CONCURRENCY` : nombre maximal d'appels membres concurrents pour l'ensemble des serveurs, `4` par défaut.
- `SYNC_BOT_MEMBERS` : inclut les comptes bots dans la réconciliation lorsqu'il vaut `true`, `false` par défaut.
- `HEALTHCHECK_URL` : URL d'une sonde de monitoring en mode push. Si elle est renseignée, le bot y envoie une requête `GET` toutes les 45 secondes tant qu'il est connecté à Discord et que son dernier appel à l'API n'a pas échoué (erreur réseau ou 5xx). Vide par défaut (healthcheck désactivé).

Un serveur dont l'API retourne `validation.ready=false` reste connecté, mais les fonctionnalités membres restent désactivées jusqu'à ce que son catalogue soit prêt.

Pour l’XP texte, autoriser **Voir le salon** et **Voir les anciens messages** dans les salons configurés. Le bot consulte l’historique pour pondérer l’activité sur les 168 dernières heures et repérer le message précédent. Configurer les préfixes de commandes à exclure dans **Progression XP** du backoffice.

La même page permet d’associer un bonus d’XP à chaque rôle Discord du serveur. L’API retient le bonus de rôle le plus élevé détenu par le membre et y ajoute son bonus Nitro.

En vocal, chaque période de cinq minutes rapporte 15 XP à plusieurs et 3 XP à une personne seule. Partager son écran pendant toute la période ajoute 5 XP. Ces valeurs se règlent dans **Progression XP**.

La commande `/bienvenue` rejoue l’accueil d’un membre arrivé pendant que le bot était éteint. Elle est réservée par défaut aux personnes qui peuvent gérer le serveur.

Déployer le backoffice et sa migration avant cette version du bot pour activer le calcul pondéré et le plafond journalier de 36 périodes vocales de cinq minutes.


Liens utiles :


- Site web Camélia Studio : https://camelia-studio.org
- Site web CILA : https://cila.camelia-studio.org
- Notre serveur Discord : https://discord.gg/nBuZ9vJ


## Fonctionnalités actuelles

### Message de bienvenue
![image](https://concepts.esenjin.xyz/cyla/v2/file/62D207.png)


Un message de bienvenue qui *invoque* l'utilisateur qui vient d'arriver sur le serveur. Cela lui détermine une rareté aléatoire (de 1★ à 5★) et lui attribue un *rôle* ainsi qu'un *élément*. La phrase d'accueil est sélectionnée au hasard parmi une liste (qui dépend de la rareté obtenue).


### Message d'au-revoir
![image](https://concepts.esenjin.xyz/cyla/v2/file/B4CAA0.png)


Un message d'au-revoir qui mentionne la personne lorsqu'elle quitte le serveur. La phrase d'adieu est sélectionnée au hasard parmi une liste (qui dépend de la rareté obtenue).


### Fiche de personnage
![image](https://concepts.esenjin.xyz/cyla/v2/file/339FF0.png)


La fiche avec les caratéristiques principales du personnage. Peut s'obtenir avec la commande `/ficheperso`.


## Publier une version

Pousser un tag `X.Y.Z` depuis `master` crée la release en brouillon avec ses notes, lance les tests, pousse l'image Docker, puis attache `gachamelia.jar` et publie la release. Les workflows viennent de [`ci-common`](https://git.crystalyx.net/camelia-studio/ci-common).

Le titre et les notes se modifient ensuite sur la release. Une release préparée à la main avant le tag garde les siens.
