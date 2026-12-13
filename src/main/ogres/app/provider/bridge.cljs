(ns ogres.app.provider.bridge
  "Pont d'extension pour la page hôte (davyd.eu).

  Ogres n'écoute aucun message : une page extérieure ne peut rien lui
  transmettre. Ce namespace ajoute un écouteur minimal qui accepte les
  images envoyées par la page qui l'affiche, les pousse dans les chemins
  normaux d'import, et renvoie un accusé de réception.

  Messages attendus :
    { type: \"ogres/token-image\"
      id:   \"m1734...\"
      url:  \"data:image/webp;base64,...\"
      name: \"Aldric\" }

    { type: \"ogres/scene-image\"
      id:   \"m1734...\"
      url:  \"data:image/webp;base64,...\"
      name: \"Taverne\" }

  L'accusé renvoyé à l'expéditeur est :
    { type: \"ogres/ack\", id: \"m1734...\", ok: true }

  Le jeton rejoint la bibliothèque ; l'image de scène devient le fond de
  la scène courante. Dans les deux cas l'image suit le traitement
  habituel : vignette, IndexedDB, état. Rien ne quitte le navigateur."
  (:require [ogres.app.provider.events :as events]
            [uix.core :as uix :refer [defui $]]))

(def ^:private origins
  "Origines autorisées à parler à l'application. Le poste local sert au
  développement du site ; sans cette liste, n'importe quel cadre pourrait
  injecter des images."
  #{"https://davyd.eu"
    "https://www.davyd.eu"
    "http://localhost:4321"
    "http://127.0.0.1:4321"
    "http://127.0.0.1:8920"
    "http://127.0.0.1:8921"
    "http://127.0.0.1:8922"
    "http://127.0.0.1:8923"
    "http://127.0.0.1:8924"})

(def ^:private types #{"ogres/token-image" "ogres/scene-image"})

(defn ^:private message-ogres?
  [data]
  (and (some? data) (contains? types (.-type data))))

(defn ^:private repondre
  "Renvoie l'accusé au cadre qui a posé la question, et à lui seul :
  la cible est l'origine validée, pas une origine fixe."
  [^js event ok? id]
  (when-let [source (.-source event)]
    (.postMessage source
                  #js {"type" "ogres/ack"
                       "id" (or id "")
                       "ok" (boolean ok?)}
                  (.-origin event))))

(defn ^:private envoyer
  [publish ^js event]
  (let [^js data (.-data event)
        id (or (.-id data) "")
        url (.-url data)
        name (or (.-name data) "")]
    (-> (js/fetch url)
        (.then (fn [^js res] (.blob res)))
        (.then (fn [blob]
                 (case (.-type data)
                   "ogres/token-image" (publish :image/create-token [blob name])
                   "ogres/scene-image" (publish :image/create-scene [blob name])
                   nil)
                 (repondre event true id)))
        (.catch (fn [err]
                  (js/console.error "ogres bridge:" err)
                  (repondre event false id))))))

(defui listener
  "Composant sans rendu : branche l'écouteur de messages tant qu'il est
  monté. Monté près de la racine, donc présent quelle que soit la page."
  []
  (let [publish (events/use-publish)]
    (uix/use-effect
     (fn []
       (let [on-message
             (fn [^js event]
               (when (and (contains? origins (.-origin event))
                          (message-ogres? (.-data event)))
                 (envoyer publish event)))]
         (.addEventListener js/window "message" on-message)
         (fn []
           (.removeEventListener js/window "message" on-message))))
     [publish]))
  nil)
