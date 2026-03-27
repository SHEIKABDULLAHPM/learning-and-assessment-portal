"""
Shared Flask extensions.

Centralizing extensions here prevents circular imports: both
``app/__init__.py`` (factory) and ``app/websocket/handlers.py``
(event handlers) import ``socketio`` from this module instead of
importing from each other.
"""
from flask_socketio import SocketIO

socketio = SocketIO()
