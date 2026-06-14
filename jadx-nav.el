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

(defcustom jadx-nav--open-class--display-buffer-action #'display-buffer-same-window
  "Controls the way jadx-nav opens a new jadx-mode window when it displays a class.

See help for display-buffer for options; the value of this variable is
passed to that function's ACTION parameter. As an extension, the special
symbol 'switch uses switch-to-buffer instead of pop-to-buffer, but only
where that seems to make sense.")

(defvar-local jadx-nav--classes nil
  "List of class descriptors from the server.")

(defvar jadx-nav-mode-map
  (let ((map (make-sparse-keymap)))
    (set-keymap-parent map outline-mode-map)
    (keymap-set map "M-RET" #'jadx-nav-open-class)
    (keymap-set map "C-<down-mouse-1>" #'jadx-nav-open-class-at-mouse)
    map)
  "Keymap for jadx-nav-mode.")

(defun jadx-nav--outline-level ()
  (if (looking-at outline-regexp) ;; outline-level assumes point is in column 0
      (1+ (length (match-string 1)))
    1))

(define-derived-mode jadx-nav-mode outline-mode "jadx-nav"
  "Major mode for navigating APK class trees.

\\{jadx-nav-mode-map}"
  :group 'jadx
  (setq-local buffer-read-only t))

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
	      ;; it's possible this APK is already open, so get it in to a clean state
	      (setq buffer-read-only nil)
	      (erase-buffer)
              (jadx-nav-mode) ;; this kills the values of the variables, so it has to happen early on

              (setq jadx-nav--apk-path apk-path
		    jadx-nav--classes classes)
              (jadx-nav--render-tree classes)
              (goto-char (point-min)))
            (pop-to-buffer buf))))
      (message "Opened %s" apk-path))))

(defun jadx-nav--render-tree (classes)
  "Render a tree view of CLASSES in the current buffer.

CLASSES is a list of class descriptors from the server."
  (let ((inhibit-read-only t))
    (erase-buffer))

  (let ((packages (make-hash-table :test 'equal))
	(inhibit-read-only t))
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
    
    (dolist (pkg (sort (hash-table-keys packages) 'string<))
      (insert (format "* %s\n" pkg))
      (dolist (cls (reverse (gethash pkg packages)))
        (insert (format "\t%s\n" (plist-get cls :classname)))))))

(defun jadx-nav--custom-display-buffer (buf action)
  (if (eq action 'switch)
      (switch-to-buffer buf)
    (pop-to-buffer buf action)))

(defun jadx-nav--package-before-point ()
  (unless (derived-mode-p 'jadx-nav-mode)
    (error "Not in jadx-nav-mode"))

  (if (outline-on-heading-p)
    (error "Package before point: Already on package"))

  (save-excursion
    (outline-previous-heading)
    (let* ((line (thing-at-point 'line))
	   (m (string-match "\\*[\t ]+\\(.*\\)" line)))

      (unless (= m 0)
	(error "Unexpected package line syntax"))

      (match-string 1 line))))

(defun jadx-nav--class-at-point ()
  (unless (derived-mode-p 'jadx-nav-mode)
    (error "Not in jadx-nav-mode"))

  (let* ((class-line (thing-at-point 'line))
	 (class (string-trim class-line))
	 (package (jadx-nav--package-before-point)))
    
    (if (string-empty-p class)
        (message "No class on this line")
      (concat package "." class))))

(defun jadx-nav-open-class-at-mouse (event)
  "Open the class at location of mouse event in jadx-mode."
  (interactive "e")
  (let* ((posn (event-start event))
	 (win (posn-window posn))
	 (buf (window-buffer win))
	 (pos (posn-point posn)))
    (when (and win buf)
      (with-current-buffer buf
	(save-excursion
	  (goto-char pos)
	  (jadx-nav-open-class))))))
	 

(defun jadx-nav-open-class ()
  "Open the class at point in jadx-mode."
  (interactive)
  (unless (derived-mode-p 'jadx-nav-mode)
    (error "Not in jadx-nav-mode"))

  (let ((class (jadx-nav--class-at-point)))
    (jadx-open-class jadx-nav--open-class--display-buffer-action jadx-nav--apk-path class)))


(provide 'jadx-nav)
