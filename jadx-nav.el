;;; jadx-nav.el --- APK navigation and class tree browser -*- lexical-binding: t; -*-

;; Copyright (C) 2026 jadx-emacs contributors
;; Author: jadx-emacs

;; This file is not part of GNU Emacs.

;;; Commentary:

;; Provides a tree view of classes organized by package hierarchy.
;; Allows navigation to class decompilation.

;;; Code:

(require 'outline)
(require 'jadx-server)
(require 'jadx-mode)

(defvar-local jadx-nav--apk-path nil
  "The APK path for the current navigation buffer.")

(defvar-local jadx-nav--classes nil
  "List of class descriptors from the server.")

(defvar jadx-nav-mode-map
  (let ((map (make-sparse-keymap)))
    (set-keymap-parent map outline-mode-map)
    (define-key map (kbd "RET") #'jadx-nav-open-class)
    map)
  "Keymap for jadx-nav-mode.")

(define-derived-mode jadx-nav-mode outline-mode "jadx-nav"
  "Major mode for navigating APK class trees.

\\{jadx-nav-mode-map}"
  :group 'jadx
  (setq-local outline-regexp "^[^ \t]"))

(defun jadx-nav-show (apk-path)
  "Show the class tree for an APK in a new buffer.

APK-PATH is the absolute path to the APK file."
  (jadx-server-list-classes apk-path
    (lambda (result)
      (if (plist-get result :error)
          (message "Error listing classes: %s" (plist-get result :error))
        (let ((classes (plist-get result :classes))
              (buffer-name (format "*jadx: %s*"
                                  (file-name-nondirectory apk-path))))
          (let ((buf (get-buffer-create buffer-name)))
            (with-current-buffer buf
              (setq jadx-nav--apk-path apk-path
                    jadx-nav--classes classes)
              (jadx-nav--render-tree classes)
              (jadx-nav-mode)
              (goto-char (point-min)))
            (pop-to-buffer buf)))))))

(defun jadx-nav--render-tree (classes)
  "Render a tree view of CLASSES in the current buffer.

CLASSES is a list of class descriptors from the server."
  (let ((inhibit-read-only t))
    (erase-buffer))
  ;; Group classes by package
  (let ((packages (make-hash-table :test 'equal)))
    (dolist (cls classes)
      (let* ((name (plist-get cls :name))
             (parts (split-string name "\\."))
             (pkg (string-join (butlast parts) "."))
             (classname (car (last parts))))
        (unless (gethash pkg packages)
          (puthash pkg () packages))
        (puthash pkg (cons (list :name name :classname classname)
                          (gethash pkg packages))
                packages)))
    ;; Render packages and classes
    (dolist (pkg (sort (hash-table-keys packages) 'string<))
      (insert (format "%s\n" pkg))
      (dolist (cls (reverse (gethash pkg packages)))
        (insert (format "  %s\n" (plist-get cls :classname)))))))

(defun jadx-nav-open-class ()
  "Open the class at point in jadx-mode."
  (interactive)
  (unless (derived-mode-p 'jadx-nav-mode)
    (error "Not in jadx-nav-mode"))
  (let ((line (string-trim (thing-at-point 'line))))
    (if (string-empty-p line)
        (message "No class on this line")
      ;; Try to find the fully-qualified class name
      (let ((classes jadx-nav--classes)
            (target nil))
        (dolist (cls classes)
          (when (string-match (regexp-quote line) (plist-get cls :name))
            (setq target cls)))
        (if target
            (jadx-open-class jadx-nav--apk-path (plist-get target :name))
          (message "Could not find class: %s" line))))))

(provide 'jadx-nav)
;;; jadx-nav.el ends here
