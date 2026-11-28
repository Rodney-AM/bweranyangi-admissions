package ug.bweranyangi.server.common

/** Rule violations, turned into clean JSON errors by the routes (403 / 404 / 422) */
class ForbiddenException(message: String) : Exception(message)
class NotFoundException(message: String) : Exception(message)
class BadRequestException(message: String) : Exception(message)
