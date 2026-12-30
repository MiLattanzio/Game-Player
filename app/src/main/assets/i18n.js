(function (root) {
  "use strict";
  const messages = {
    en: {
      cheat_title: "Cheat editor",
      back_game: "Back to game",
      cheat_hint:
        "Game paused · Changes affect the current session. Save in the game to keep them.",
      cheat_requires_game:
        "The cheat editor requires an RPG Maker MV/MZ game session already in progress.",
      cheat_search: "Search by name or ID",
      lock: "Lock",
      unlock: "Unlock",
      locked: "Value locked · {0}",
      unlocked: "Value unlocked · {0}",
      locks: "Locks ({0}/{1})",
      lock_clear: "Remove all locks",
      lock_remove: "Remove",
      lock_prompt: "Restore saved locks?",
      lock_prompt_hint: "Restoring these values replaces the current ones. You can enable them individually later under Locks.",
      lock_skip: "Not now",
      lock_restore: "Restore",
      lock_skipped: "Could not restore {0} locks. Check them under Locks.",
      lock_unavailable: "Value unavailable",
      lock_save_error: "Could not save this lock.",
      lock_hint: "Lock applies the entered value and holds it during play. Unlocking leaves the current value in place. Locking story switches or variables can halt events.",
      apply: "Apply",
      out_of_range: "Value out of range",
      gold: "Gold",
      heal_party: "Heal the whole party",
      party_healed: "Party healed",
      apply_json: "Apply JSON",
      variable_updated: "Variable updated",
      limit_results: "Showing 200 results. Narrow your search.",
      applied: "Change applied: {0}",
      level: "Level",
      party: "Party",
      items: "Items",
      weapons: "Weapons",
      armors: "Armor",
      switches: "Switches",
      variables: "Variables",
      advanced: "Advanced",
      invalid_number: "Invalid number",
      no_saves: "No saves",
      unsaved_open:
        "You have unsaved changes. Save them or select Open again to discard them.",
      select_save: "Import or select a save",
      pending_changes: "Unsaved changes",
      no_changes: "No changes",
      value_changed: "Value changed. Select Save changes to write it.",
      empty_section:
        "No values in this section. Try Advanced for plugin fields or JSON saves.",
      save_verification: "Save verification failed",
      backup_dirty:
        "Save your changes or reopen the file before restoring a backup.",
      backup_restored:
        "Backup restored. The replaced version has been kept as the new backup.",
      auto_backup: "Automatic backup enabled",
      actor: "Actor {0}",
      values_count: "{0} values",
      values_count_one: "1 value",
      saved_file:
        "Saved · {0}\nThe previous file is available under Restore backup.",
      editor_title: "Saves · GamePlayer",
      saves: "Saves",
      back: "Back",
      import_file: "Import file",
      import_folder: "Import from game folder",
      refresh: "Refresh list",
      save_slot: "Save file",
      select_file: "Select a file",
      open: "Open",
      export: "Export",
      restore_backup: "Restore backup",
      editor_hint: "Select a slot or import an MV, MZ or JSON save.",
      save_sections: "Save sections",
      search_placeholder: "Search by name, ID or path",
      search_values: "Search values",
      editor_empty_title: "Your progress, under control.",
      editor_empty_body:
        "Edit party, inventory, switches and variables. Plugin data is preserved and every write creates a backup.",
      reload_save_hint:
        "Close and reload the game session to apply an edited save.",
      previous: "← Previous",
      next: "Next →",
      save_changes: "Save changes",
      save_object: "The save must contain a JSON object",
      empty_large_file: "File is empty or too large",
      inflated_large: "Decompressed save is too large",
      save_format: "Unrecognized format: use an MV, MZ or JSON save",
      readonly_path: "This path cannot be edited",
      missing_path: "Path not found",
      save_error: "Save error",
      plugin_save_name: "Invalid plugin save name",
      save_missing: "Save not found",
      path_string: "Path must be a string",
      desktop_path: "Desktop path not allowed",
      desktop_access: "Access is limited to the current game files",
      game_files_error: "Game file error",
      write_mode: "Unsupported write mode",
      save_utf8: "Writing saves requires UTF-8",
      save_text: "Writing requires a text save",
      directory_options: "Unsupported directory reading options",
      encoding: "Unsupported encoding: {0}",
      desktop_function: "Unsupported desktop function: fs.{0}",
      desktop_module: "Desktop module not supported on Android: {0}",
    },
    it: {
      cheat_title: "Cheat editor",
      back_game: "Torna al gioco",
      cheat_hint:
        "Gioco in pausa · Le modifiche agiscono sulla partita in corso. Salva dal gioco per conservarle.",
      cheat_requires_game:
        "Il cheat editor richiede una partita RPG Maker MV/MZ già avviata.",
      cheat_search: "Cerca nome o ID",
      lock: "Blocca",
      unlock: "Sblocca",
      locked: "Valore bloccato · {0}",
      unlocked: "Valore sbloccato · {0}",
      locks: "Blocchi ({0}/{1})",
      lock_clear: "Rimuovi tutti i blocchi",
      lock_remove: "Rimuovi",
      lock_prompt: "Riattivare i blocchi salvati?",
      lock_prompt_hint: "I valori elencati sostituiranno quelli attuali. Puoi anche riattivarli singolarmente più tardi in Blocchi.",
      lock_skip: "Non ora",
      lock_restore: "Riattiva",
      lock_skipped: "Blocchi non riattivati · {0}. Controllali in Blocchi.",
      lock_unavailable: "Valore non disponibile",
      lock_save_error: "Impossibile salvare il blocco.",
      lock_hint: "Blocca applica il valore inserito e lo mantiene durante la partita. Sblocca lascia il valore attuale. Bloccare switch o variabili della storia può fermare gli eventi.",
      apply: "Applica",
      out_of_range: "Valore fuori intervallo",
      gold: "Oro",
      heal_party: "Ripristina tutto il party",
      party_healed: "Party ripristinato",
      apply_json: "Applica JSON",
      variable_updated: "Variabile aggiornata",
      limit_results: "Mostrati 200 risultati. Restringi la ricerca.",
      applied: "Modifica applicata: {0}",
      level: "Livello",
      party: "Party",
      items: "Oggetti",
      weapons: "Armi",
      armors: "Armature",
      switches: "Switch",
      variables: "Variabili",
      advanced: "Avanzate",
      invalid_number: "Numero non valido",
      no_saves: "Nessun salvataggio",
      unsaved_open:
        "Ci sono modifiche non salvate. Salva oppure premi di nuovo Apri per scartarle.",
      select_save: "Importa o seleziona un salvataggio",
      pending_changes: "Modifiche da salvare",
      no_changes: "Nessuna modifica",
      value_changed: "Valore modificato. Premi Salva modifiche per scriverlo.",
      empty_section:
        "Nessun valore in questa sezione. Prova Avanzate per i campi dei plugin o i salvataggi JSON.",
      save_verification: "Verifica del salvataggio fallita",
      backup_dirty:
        "Salva le modifiche o riapri il file prima di ripristinare il backup.",
      backup_restored:
        "Backup ripristinato. La versione sostituita è conservata come nuovo backup.",
      auto_backup: "Backup automatico attivo",
      actor: "Attore {0}",
      values_count: "{0} valori",
      values_count_one: "1 valore",
      saved_file:
        "Salvato · {0}\nIl file precedente è disponibile in Ripristina backup.",
      editor_title: "Salvataggi · GamePlayer",
      saves: "Salvataggi",
      back: "Indietro",
      import_file: "Importa file",
      import_folder: "Importa dalla cartella del gioco",
      refresh: "Aggiorna elenco",
      save_slot: "Salvataggio",
      select_file: "Seleziona un file",
      open: "Apri",
      export: "Esporta",
      restore_backup: "Ripristina backup",
      editor_hint:
        "Seleziona uno slot oppure importa un salvataggio MV, MZ o JSON.",
      save_sections: "Sezioni salvataggio",
      search_placeholder: "Cerca nome, ID o percorso",
      search_values: "Cerca valori",
      editor_empty_title: "I tuoi progressi, sotto controllo.",
      editor_empty_body:
        "Modifica party, inventario, switch e variabili. I dati dei plugin vengono conservati e ogni scrittura crea una copia di backup.",
      reload_save_hint:
        "Chiudi e ricarica la partita per applicare un salvataggio modificato.",
      previous: "← Precedenti",
      next: "Successivi →",
      save_changes: "Salva modifiche",
      save_object: "Il salvataggio deve contenere un oggetto JSON",
      empty_large_file: "File vuoto o troppo grande",
      inflated_large: "Salvataggio decompresso troppo grande",
      save_format: "Formato non riconosciuto: usa un salvataggio MV, MZ o JSON",
      readonly_path: "Percorso non modificabile",
      missing_path: "Percorso non trovato",
      save_error: "Errore salvataggio",
      plugin_save_name: "Nome salvataggio del plugin non valido",
      save_missing: "Salvataggio non trovato",
      path_string: "Il percorso deve essere una stringa",
      desktop_path: "Percorso desktop non consentito",
      desktop_access: "Accesso consentito soltanto ai file del gioco corrente",
      game_files_error: "Errore nei file del gioco",
      write_mode: "Modalità di scrittura non supportata",
      save_utf8: "La scrittura dei salvataggi richiede UTF-8",
      save_text: "La scrittura richiede un salvataggio testuale",
      directory_options: "Opzioni di lettura cartella non supportate",
      encoding: "Codifica non supportata: {0}",
      desktop_function: "Funzione desktop non supportata: fs.{0}",
      desktop_module: "Modulo desktop non supportato su Android: {0}",
    },
  };
  function create(locale) {
    const language =
      String(locale || "en")
        .toLowerCase()
        .split(/[-_]/)[0] === "it"
        ? "it"
        : "en";
    function t(key, ...args) {
      const message = messages[language][key] ?? messages.en[key];
      if (message === undefined) throw new Error("Missing translation: " + key);
      return message.replace(/\{(\d+)\}/g, (match, index) =>
        index < args.length ? String(args[index]) : match,
      );
    }
    function localize(document) {
      document.documentElement.lang = language;
      document.querySelectorAll("[data-i18n]").forEach((element) => {
        element.textContent = t(element.dataset.i18n);
      });
      for (const attribute of ["placeholder", "aria-label"]) {
        document
          .querySelectorAll("[data-i18n-" + attribute + "]")
          .forEach((element) => {
            element.setAttribute(
              attribute,
              t(element.getAttribute("data-i18n-" + attribute)),
            );
          });
      }
    }
    return { language, t, localize };
  }
  root.PlayerI18n = create(root.PlayerLanguage);
  if (typeof module === "object" && module.exports)
    module.exports = { create, messages };
})(typeof globalThis === "undefined" ? window : globalThis);
